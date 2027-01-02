// Package sshdial membangun rantai koneksi SSH:
// TCP -> (Proxy HTTP CONNECT/SOCKS5) -> payload HTTP -> TLS/SNI -> SSH password-only.
package sshdial

import (
	"bufio"
	"context"
	"crypto/tls"
	"encoding/binary"
	"fmt"
	"io"
	"net"
	"strconv"
	"strings"
	"time"

	xssh "golang.org/x/crypto/ssh"

	"lapis.id/engine/internal/model"
	"lapis.id/engine/internal/payload"
)

// DialFunc dipakai untuk membuka koneksi TCP (bisa diganti di test).
type DialFunc func(ctx context.Context, network, addr string) (net.Conn, error)

// Options adalah parameter rantai dial SSH.
type Options struct {
	Host              string
	Port              int
	Username          string
	Password          string
	Mode              string // DIRECT | PAYLOAD | SNI | PROXY
	Payload           string
	SNI               string
	VerifyCertificate bool
	ProxyType         string // http | socks5
	Proxy             string // host:port (sudah dinormalisasi)
	// KnownHostsFile: file known_hosts (TOFU). Kosong = in-memory per proses.
	KnownHostsFile string
	Timeout        time.Duration
	// Logf mencatat progres tanpa rahasia (password, payload).
	Logf func(format string, args ...any)
}

const (
	defaultTimeout     = 15 * time.Second
	payloadRespTimeout = 4 * time.Second
	maxHTTPHeaderBytes = 64 * 1024
)

// Dial menjalankan rantai dial lalu handshake SSH (password saja).
// Error tidak pernah memuat password.
func Dial(ctx context.Context, opts Options, dialer DialFunc) (*xssh.Client, error) {
	if dialer == nil {
		d := &net.Dialer{}
		dialer = d.DialContext
	}
	if opts.Timeout <= 0 {
		opts.Timeout = defaultTimeout
	}
	if opts.Port <= 0 || opts.Port > 65535 {
		return nil, fmt.Errorf("port SSH tidak valid: %d", opts.Port)
	}
	if strings.TrimSpace(opts.Host) == "" {
		return nil, fmt.Errorf("host SSH kosong")
	}
	if opts.Username == "" {
		return nil, fmt.Errorf("username SSH kosong")
	}
	logf := opts.Logf
	if logf == nil {
		logf = func(string, ...any) {}
	}

	ctx, cancel := context.WithTimeout(ctx, opts.Timeout)
	defer cancel()

	mode := strings.ToUpper(strings.TrimSpace(opts.Mode))
	if mode == "" {
		mode = "DIRECT"
	}
	sshAddr := net.JoinHostPort(opts.Host, strconv.Itoa(opts.Port))
	sni := strings.TrimSpace(opts.SNI)

	var conn net.Conn
	var err error

	switch mode {
	case "DIRECT":
		logf("SSH direct ke %s", sshAddr)
		conn, err = dialer(ctx, "tcp", sshAddr)
		if err != nil {
			return nil, fmt.Errorf("koneksi TCP ke %s gagal: %w", sshAddr, err)
		}

	case "SNI":
		if sni == "" {
			return nil, fmt.Errorf("mode SNI membutuhkan SNI host")
		}
		logf("SSH mode SNI ke %s (SNI %s)", sshAddr, sni)
		conn, err = dialer(ctx, "tcp", sshAddr)
		if err != nil {
			return nil, fmt.Errorf("koneksi TCP ke %s gagal: %w", sshAddr, err)
		}
		conn, err = wrapTLS(ctx, conn, sni, opts.VerifyCertificate)
		if err != nil {
			return nil, err
		}

	case "PAYLOAD":
		logf("SSH mode payload ke %s", sshAddr)
		conn, err = dialer(ctx, "tcp", sshAddr)
		if err != nil {
			return nil, fmt.Errorf("koneksi TCP ke %s gagal: %w", sshAddr, err)
		}
		if strings.TrimSpace(opts.Payload) != "" {
			conn, err = sendPayload(conn, opts, sni)
			if err != nil {
				return nil, err
			}
		}
		if sni != "" {
			conn, err = wrapTLS(ctx, conn, sni, opts.VerifyCertificate)
			if err != nil {
				return nil, err
			}
		}

	case "PROXY":
		proxyAddr := strings.TrimSpace(opts.Proxy)
		if proxyAddr == "" {
			return nil, fmt.Errorf("mode Proxy membutuhkan alamat proxy/bug host")
		}
		proxyType := strings.ToLower(strings.TrimSpace(opts.ProxyType))
		logf("SSH mode proxy %s via %s ke %s", proxyType, proxyAddr, sshAddr)
		conn, err = dialer(ctx, "tcp", proxyAddr)
		if err != nil {
			return nil, fmt.Errorf("koneksi TCP ke proxy %s gagal: %w", proxyAddr, err)
		}
		if strings.HasPrefix(proxyType, "socks") {
			newConn, err := socks5Connect(conn, opts.Host, opts.Port)
			if err != nil {
				conn.Close()
				return nil, err
			}
			conn = newConn
		} else {
			newConn, err := httpConnect(conn, opts.Host, opts.Port)
			if err != nil {
				conn.Close()
				return nil, err
			}
			conn = newConn
		}
		if strings.TrimSpace(opts.Payload) != "" {
			conn, err = sendPayload(conn, opts, sni)
			if err != nil {
				return nil, err
			}
		}
		if sni != "" {
			conn, err = wrapTLS(ctx, conn, sni, opts.VerifyCertificate)
			if err != nil {
				return nil, err
			}
		}

	default:
		return nil, fmt.Errorf("mode SSH tidak dikenal: %q", opts.Mode)
	}

	// Handshake SSH dengan verifikasi host key (TOFU): fingerprint pertama
	// disimpan, perubahan berikutnya membatalkan koneksi (indikasi MITM).
	deadline, ok := ctx.Deadline()
	if ok {
		_ = conn.SetDeadline(deadline)
	}
	hostKeyCB, cbErr := hostKeyCallback(sshAddr, opts.KnownHostsFile, logf)
	if cbErr != nil {
		conn.Close()
		return nil, cbErr
	}
	cfg := &xssh.ClientConfig{
		User:            opts.Username,
		Auth:            []xssh.AuthMethod{xssh.Password(opts.Password)},
		HostKeyCallback: hostKeyCB,
	}
	c, chans, reqs, err := xssh.NewClientConn(conn, sshAddr, cfg)
	if err != nil {
		conn.Close()
		return nil, fmt.Errorf("handshake SSH gagal: %w", err)
	}
	_ = conn.SetDeadline(time.Time{})
	logf("SSH terautentikasi sebagai %s", opts.Username)
	return xssh.NewClient(c, chans, reqs), nil
}

// bufferedConn membaca sisa buffer dari bufio.Reader lebih dulu.
type bufferedConn struct {
	net.Conn
	r *bufio.Reader
}

func (b *bufferedConn) Read(p []byte) (int, error) {
	return b.r.Read(p)
}

func sendPayload(conn net.Conn, opts Options, sni string) (net.Conn, error) {
	host := sni
	if host == "" {
		host = opts.Host
	}
	expanded := payload.Expand(opts.Payload, host, opts.Port)
	if _, err := io.WriteString(conn, expanded); err != nil {
		conn.Close()
		return nil, fmt.Errorf("gagal mengirim payload HTTP: %w", err)
	}
	// Hanya tunggu respons bila payload tampak seperti request HTTP.
	trimmed := strings.TrimLeft(expanded, "\r\n")
	if !strings.HasPrefix(trimmed, "CONNECT ") && !strings.HasPrefix(trimmed, "GET ") &&
		!strings.HasPrefix(trimmed, "POST ") && !strings.HasPrefix(trimmed, "HEAD ") &&
		!strings.HasPrefix(trimmed, "OPTIONS ") && !strings.HasPrefix(trimmed, "PUT ") {
		return conn, nil
	}

	_ = conn.SetReadDeadline(time.Now().Add(payloadRespTimeout))
	br := bufio.NewReader(conn)
	line, err := br.ReadString('\n')
	if err == nil && strings.HasPrefix(line, "HTTP/") {
		total := len(line)
		for total < maxHTTPHeaderBytes {
			l, rerr := br.ReadString('\n')
			total += len(l)
			if rerr != nil {
				break
			}
			if l == "\r\n" || l == "\n" {
				break
			}
		}
	}
	_ = conn.SetReadDeadline(time.Time{})
	// Timeout/EOF bukan error fatal di sini: langkah berikutnya (TLS/SSH)
	// akan melaporkan kegagalan dengan jelas. Buffer tetap dipertahankan.
	return &bufferedConn{Conn: conn, r: br}, nil
}

func wrapTLS(ctx context.Context, conn net.Conn, sni string, verify bool) (net.Conn, error) {
	cfg := &tls.Config{
		ServerName:         sni,
		InsecureSkipVerify: !verify,
		MinVersion:         tls.VersionTLS12,
	}
	tc := tls.Client(conn, cfg)
	if err := tc.HandshakeContext(ctx); err != nil {
		conn.Close()
		return nil, fmt.Errorf("TLS handshake ke %s gagal: %w", sni, err)
	}
	return tc, nil
}

func httpConnect(conn net.Conn, host string, port int) (net.Conn, error) {
	target := net.JoinHostPort(host, strconv.Itoa(port))
	req := "CONNECT " + target + " HTTP/1.1\r\nHost: " + target + "\r\nProxy-Connection: Keep-Alive\r\n\r\n"
	if _, err := io.WriteString(conn, req); err != nil {
		return nil, fmt.Errorf("gagal mengirim CONNECT ke proxy: %w", err)
	}
	_ = conn.SetReadDeadline(time.Now().Add(defaultTimeout))
	br := bufio.NewReader(conn)
	status, err := br.ReadString('\n')
	if err != nil {
		return nil, fmt.Errorf("proxy HTTP tidak merespons: %w", err)
	}
	status = strings.TrimRight(status, "\r\n")
	for {
		line, err := br.ReadString('\n')
		if err != nil {
			return nil, fmt.Errorf("respons proxy HTTP terputus: %w", err)
		}
		if line == "\r\n" || line == "\n" {
			break
		}
	}
	_ = conn.SetReadDeadline(time.Time{})
	fields := strings.Fields(status)
	if len(fields) < 2 || !strings.HasPrefix(fields[0], "HTTP/") {
		return nil, fmt.Errorf("respons proxy HTTP tidak valid")
	}
	code, err := strconv.Atoi(fields[1])
	if err != nil || code < 200 || code > 299 {
		return nil, fmt.Errorf("proxy HTTP menolak CONNECT: %s", status)
	}
	return &bufferedConn{Conn: conn, r: br}, nil
}

func socks5Connect(conn net.Conn, host string, port int) (net.Conn, error) {
	_ = conn.SetDeadline(time.Now().Add(defaultTimeout))
	if _, err := conn.Write([]byte{5, 1, 0}); err != nil {
		return nil, fmt.Errorf("gagal mengirim greeting SOCKS5 ke proxy: %w", err)
	}
	resp := make([]byte, 2)
	if _, err := io.ReadFull(conn, resp); err != nil {
		return nil, fmt.Errorf("proxy SOCKS5 tidak merespons: %w", err)
	}
	if resp[0] != 5 || resp[1] != 0 {
		return nil, fmt.Errorf("proxy SOCKS5 menolak metode no-auth")
	}
	req := []byte{5, 1, 0}
	ip := net.ParseIP(host)
	if ip4 := ip.To4(); ip4 != nil {
		req = append(req, 1)
		req = append(req, ip4...)
	} else if ip6 := ip.To16(); ip6 != nil {
		req = append(req, 4)
		req = append(req, ip6...)
	} else {
		if len(host) > 255 {
			return nil, fmt.Errorf("host proxy terlalu panjang")
		}
		req = append(req, 3, byte(len(host)))
		req = append(req, host...)
	}
	req = binary.BigEndian.AppendUint16(req, uint16(port))
	if _, err := conn.Write(req); err != nil {
		return nil, fmt.Errorf("gagal mengirim permintaan SOCKS5: %w", err)
	}
	hdr := make([]byte, 4)
	if _, err := io.ReadFull(conn, hdr); err != nil {
		return nil, fmt.Errorf("respons SOCKS5 terputus: %w", err)
	}
	if hdr[0] != 5 {
		return nil, fmt.Errorf("versi respons SOCKS5 tidak valid")
	}
	if hdr[1] != 0 {
		return nil, fmt.Errorf("proxy SOCKS5 gagal CONNECT (kode %d)", hdr[1])
	}
	var addrLen int
	switch hdr[3] {
	case 1:
		addrLen = 4 + 2
	case 4:
		addrLen = 16 + 2
	case 3:
		l := make([]byte, 1)
		if _, err := io.ReadFull(conn, l); err != nil {
			return nil, fmt.Errorf("respons SOCKS5 terputus: %w", err)
		}
		addrLen = int(l[0]) + 2
	default:
		return nil, fmt.Errorf("tipe alamat respons SOCKS5 tidak dikenal")
	}
	if _, err := io.CopyN(io.Discard, conn, int64(addrLen)); err != nil {
		return nil, fmt.Errorf("respons SOCKS5 terputus: %w", err)
	}
	_ = conn.SetDeadline(time.Time{})
	return conn, nil
}

// DialProfile adalah jembatan dari model.Profile + Settings ke Dial.
func DialProfile(ctx context.Context, p model.Profile, s model.Settings, dialer DialFunc, logf func(string, ...any)) (*xssh.Client, error) {
	p = p.Normalized()
	s = s.Normalized()
	return Dial(ctx, Options{
		Host:              p.Host,
		Port:              p.Port,
		Username:          p.Username,
		Password:          p.Password,
		Mode:              p.Mode,
		Payload:           p.Payload,
		SNI:               p.SNI,
		VerifyCertificate: p.VerifyCertificate,
		ProxyType:         p.ProxyType,
		Proxy:             model.EffectiveProxy(p, s),
		KnownHostsFile:    s.KnownHostsFile,
		Logf:              logf,
	}, dialer)
}
