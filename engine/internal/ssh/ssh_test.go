package sshdial

import (
	"bufio"
	"context"
	"crypto/ed25519"
	"crypto/rand"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/binary"
	"fmt"
	"io"
	"math/big"
	"net"
	"strconv"
	"strings"
	"sync"
	"testing"
	"time"

	xssh "golang.org/x/crypto/ssh"
)

func newHostKey(t *testing.T) xssh.Signer {
	t.Helper()
	_, priv, err := ed25519.GenerateKey(rand.Reader)
	if err != nil {
		t.Fatal(err)
	}
	signer, err := xssh.NewSignerFromKey(priv)
	if err != nil {
		t.Fatal(err)
	}
	return signer
}

func newSSHConfig(t *testing.T, user, password string) *xssh.ServerConfig {
	t.Helper()
	cfg := &xssh.ServerConfig{
		PasswordCallback: func(c xssh.ConnMetadata, pw []byte) (*xssh.Permissions, error) {
			if c.User() == user && string(pw) == password {
				return nil, nil
			}
			return nil, fmt.Errorf("autentikasi ditolak")
		},
	}
	cfg.AddHostKey(newHostKey(t))
	return cfg
}

type testConn struct {
	net.Conn
	r *bufio.Reader
}

func (c *testConn) Read(p []byte) (int, error) { return c.r.Read(p) }

func serveSSH(conn net.Conn, cfg *xssh.ServerConfig) {
	sc, chans, reqs, err := xssh.NewServerConn(conn, cfg)
	if err != nil {
		conn.Close()
		return
	}
	defer sc.Close()
	go xssh.DiscardRequests(reqs)
	for nc := range chans {
		if nc.ChannelType() != "session" && nc.ChannelType() != "echo" {
			_ = nc.Reject(xssh.UnknownChannelType, "tidak didukung")
			continue
		}
		ch, chReqs, err := nc.Accept()
		if err != nil {
			return
		}
		go xssh.DiscardRequests(chReqs)
		go func(c xssh.Channel) {
			defer c.Close()
			_, _ = io.Copy(c, c)
		}(ch)
	}
}

func startSSHListener(t *testing.T, cfg *xssh.ServerConfig) (host string, port int, closeFn func()) {
	t.Helper()
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	var wg sync.WaitGroup
	wg.Add(1)
	go func() {
		defer wg.Done()
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go serveSSH(c, cfg)
		}
	}()
	addr := ln.Addr().(*net.TCPAddr)
	return "127.0.0.1", addr.Port, func() {
		ln.Close()
		wg.Wait()
	}
}

// startPayloadSSHServer membaca payload HTTP sampai header selesai, membalas
// 200, lalu menjalankan server SSH di koneksi yang sama.
func startPayloadSSHServer(t *testing.T, cfg *xssh.ServerConfig, response string) (host string, port int, payloadCh <-chan string, closeFn func()) {
	t.Helper()
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	ch := make(chan string, 4)
	var wg sync.WaitGroup
	wg.Add(1)
	go func() {
		defer wg.Done()
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go func(c net.Conn) {
				br := bufio.NewReader(c)
				var sb strings.Builder
				for {
					line, err := br.ReadString('\n')
					if err != nil {
						c.Close()
						return
					}
					sb.WriteString(line)
					if line == "\r\n" || line == "\n" {
						break
					}
				}
				select {
				case ch <- sb.String():
				default:
				}
				if _, err := io.WriteString(c, response); err != nil {
					c.Close()
					return
				}
				serveSSH(&testConn{Conn: c, r: br}, cfg)
			}(c)
		}
	}()
	addr := ln.Addr().(*net.TCPAddr)
	return "127.0.0.1", addr.Port, ch, func() {
		ln.Close()
		wg.Wait()
	}
}

func openEcho(t *testing.T, c *xssh.Client) {
	t.Helper()
	ch, reqs, err := c.OpenChannel("echo", nil)
	if err != nil {
		t.Fatalf("gagal membuka channel echo: %v", err)
	}
	go xssh.DiscardRequests(reqs)
	defer ch.Close()
	if _, err := ch.Write([]byte("ping")); err != nil {
		t.Fatal(err)
	}
	buf := make([]byte, 4)
	if _, err := io.ReadFull(ch, buf); err != nil {
		t.Fatalf("gagal membaca echo: %v", err)
	}
	if string(buf) != "ping" {
		t.Fatalf("echo = %q", buf)
	}
}

func TestDialDirect(t *testing.T) {
	cfg := newSSHConfig(t, "lapis", "rahasia123")
	host, port, closeFn := startSSHListener(t, cfg)
	defer closeFn()

	c, err := Dial(context.Background(), Options{
		Host: host, Port: port, Username: "lapis", Password: "rahasia123", Mode: "DIRECT",
	}, nil)
	if err != nil {
		t.Fatalf("Dial direct gagal: %v", err)
	}
	defer c.Close()
	openEcho(t, c)
}

func TestDialDirectWrongPasswordNoLeak(t *testing.T) {
	cfg := newSSHConfig(t, "lapis", "rahasia123")
	host, port, closeFn := startSSHListener(t, cfg)
	defer closeFn()

	_, err := Dial(context.Background(), Options{
		Host: host, Port: port, Username: "lapis", Password: "salah-total", Mode: "DIRECT",
	}, nil)
	if err == nil {
		t.Fatalf("password salah seharusnya gagal")
	}
	if strings.Contains(err.Error(), "salah-total") {
		t.Fatalf("error membocorkan password: %v", err)
	}
}

func TestDialPayload(t *testing.T) {
	cfg := newSSHConfig(t, "lapis", "rahasia123")
	host, port, payloadCh, closeFn := startPayloadSSHServer(t, cfg, "HTTP/1.1 200 Connection established\r\n\r\n")
	defer closeFn()

	tpl := "CONNECT [host_port] HTTP/1.1[crlf]Host: [host][crlf]User-Agent: [ua][crlf][crlf]"
	c, err := Dial(context.Background(), Options{
		Host: host, Port: port, Username: "lapis", Password: "rahasia123",
		Mode: "PAYLOAD", Payload: tpl,
	}, nil)
	if err != nil {
		t.Fatalf("Dial payload gagal: %v", err)
	}
	defer c.Close()
	openEcho(t, c)

	select {
	case got := <-payloadCh:
		wantPrefix := "CONNECT 127.0.0.1:" + strconv.Itoa(port) + " HTTP/1.1\r\nHost: 127.0.0.1\r\nUser-Agent: "
		if !strings.HasPrefix(got, wantPrefix) {
			t.Fatalf("payload terkirim salah:\n%q\nmau prefix %q", got, wantPrefix)
		}
		if strings.Contains(got, "[") {
			t.Fatalf("placeholder belum terganti: %q", got)
		}
	case <-time.After(2 * time.Second):
		t.Fatalf("payload tidak diterima server")
	}
}

func selfSignedCert(t *testing.T, dnsName string) tls.Certificate {
	t.Helper()
	pub, priv, err := ed25519.GenerateKey(rand.Reader)
	if err != nil {
		t.Fatal(err)
	}
	tmpl := &x509.Certificate{
		SerialNumber: big.NewInt(1),
		Subject:      pkix.Name{CommonName: dnsName},
		DNSNames:     []string{dnsName},
		NotBefore:    time.Now().Add(-time.Hour),
		NotAfter:     time.Now().Add(time.Hour),
		KeyUsage:     x509.KeyUsageDigitalSignature,
		ExtKeyUsage:  []x509.ExtKeyUsage{x509.ExtKeyUsageServerAuth},
	}
	der, err := x509.CreateCertificate(rand.Reader, tmpl, tmpl, pub, priv)
	if err != nil {
		t.Fatal(err)
	}
	return tls.Certificate{Certificate: [][]byte{der}, PrivateKey: priv}
}

func TestDialSNI(t *testing.T) {
	cfg := newSSHConfig(t, "lapis", "rahasia123")
	cert := selfSignedCert(t, "sni.test")
	var mu sync.Mutex
	var seenSNI []string
	tlsCfg := &tls.Config{
		Certificates: []tls.Certificate{cert},
		GetConfigForClient: func(hello *tls.ClientHelloInfo) (*tls.Config, error) {
			mu.Lock()
			seenSNI = append(seenSNI, hello.ServerName)
			mu.Unlock()
			return nil, nil
		},
	}
	ln, err := tls.Listen("tcp", "127.0.0.1:0", tlsCfg)
	if err != nil {
		t.Fatal(err)
	}
	defer ln.Close()
	go func() {
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go serveSSH(c, cfg)
		}
	}()
	port := ln.Addr().(*net.TCPAddr).Port

	c, err := Dial(context.Background(), Options{
		Host: "127.0.0.1", Port: port, Username: "lapis", Password: "rahasia123",
		Mode: "SNI", SNI: "sni.test", VerifyCertificate: false,
	}, nil)
	if err != nil {
		t.Fatalf("Dial SNI gagal: %v", err)
	}
	openEcho(t, c)
	c.Close()
	mu.Lock()
	if len(seenSNI) == 0 || seenSNI[0] != "sni.test" {
		t.Fatalf("SNI terkirim = %v", seenSNI)
	}
	mu.Unlock()

	// Verifikasi sertifikat aktif harus menolak self-signed.
	if _, err := Dial(context.Background(), Options{
		Host: "127.0.0.1", Port: port, Username: "lapis", Password: "rahasia123",
		Mode: "SNI", SNI: "sni.test", VerifyCertificate: true,
	}, nil); err == nil {
		t.Fatalf("verifikasi sertifikat seharusnya gagal untuk self-signed")
	}

	// Mode SNI tanpa SNI harus error.
	if _, err := Dial(context.Background(), Options{
		Host: "127.0.0.1", Port: port, Username: "lapis", Password: "rahasia123", Mode: "SNI",
	}, nil); err == nil {
		t.Fatalf("mode SNI tanpa sni seharusnya error")
	}
}

func startHTTPProxy(t *testing.T) (addr string, connectLineCh <-chan string, closeFn func()) {
	t.Helper()
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	ch := make(chan string, 4)
	go func() {
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go func(c net.Conn) {
				defer c.Close()
				br := bufio.NewReader(c)
				line, err := br.ReadString('\n')
				if err != nil {
					return
				}
				for {
					h, err := br.ReadString('\n')
					if err != nil {
						return
					}
					if h == "\r\n" || h == "\n" {
						break
					}
				}
				line = strings.TrimRight(line, "\r\n")
				select {
				case ch <- line:
				default:
				}
				fields := strings.Fields(line)
				if len(fields) < 2 || fields[0] != "CONNECT" {
					io.WriteString(c, "HTTP/1.1 405 Method Not Allowed\r\n\r\n")
					return
				}
				target, err := net.DialTimeout("tcp", fields[1], 3*time.Second)
				if err != nil {
					io.WriteString(c, "HTTP/1.1 502 Bad Gateway\r\n\r\n")
					return
				}
				defer target.Close()
				io.WriteString(c, "HTTP/1.1 200 Connection established\r\n\r\n")
				done := make(chan struct{}, 2)
				go func() {
					io.Copy(target, br)
					done <- struct{}{}
				}()
				go func() {
					io.Copy(c, target)
					done <- struct{}{}
				}()
				<-done
			}(c)
		}
	}()
	return ln.Addr().String(), ch, func() { ln.Close() }
}

func TestDialProxyHTTPConnect(t *testing.T) {
	cfg := newSSHConfig(t, "lapis", "rahasia123")
	host, targetPort, payloadCh, closeTarget := startPayloadSSHServer(t, cfg, "HTTP/1.1 200 OK\r\n\r\n")
	defer closeTarget()
	proxyAddr, connectCh, closeProxy := startHTTPProxy(t)
	defer closeProxy()

	tpl := "CONNECT [host_port] HTTP/1.1[crlf]Host: [host][crlf][crlf]"
	c, err := Dial(context.Background(), Options{
		Host: host, Port: targetPort, Username: "lapis", Password: "rahasia123",
		Mode: "PROXY", ProxyType: "http", Proxy: proxyAddr, Payload: tpl,
	}, nil)
	if err != nil {
		t.Fatalf("Dial proxy HTTP gagal: %v", err)
	}
	defer c.Close()
	openEcho(t, c)

	select {
	case line := <-connectCh:
		want := "CONNECT " + net.JoinHostPort(host, strconv.Itoa(targetPort)) + " HTTP/1.1"
		if line != want {
			t.Fatalf("CONNECT line = %q, mau %q", line, want)
		}
	case <-time.After(2 * time.Second):
		t.Fatalf("proxy tidak menerima CONNECT")
	}
	select {
	case got := <-payloadCh:
		if !strings.HasPrefix(got, "CONNECT "+host+":"+strconv.Itoa(targetPort)+" HTTP/1.1\r\n") {
			t.Fatalf("payload via proxy salah: %q", got)
		}
	case <-time.After(2 * time.Second):
		t.Fatalf("payload tidak diterima target")
	}
}

func TestDialProxySocks5(t *testing.T) {
	cfg := newSSHConfig(t, "lapis", "rahasia123")
	host, targetPort, closeTarget := startSSHListener(t, cfg)
	defer closeTarget()

	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer ln.Close()
	go func() {
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go func(c net.Conn) {
				defer c.Close()
				hdr := make([]byte, 2)
				if _, err := io.ReadFull(c, hdr); err != nil {
					return
				}
				io.ReadFull(c, make([]byte, int(hdr[1])))
				c.Write([]byte{5, 0})
				req := make([]byte, 4)
				if _, err := io.ReadFull(c, req); err != nil {
					return
				}
				var hostPart string
				switch req[3] {
				case 1:
					b := make([]byte, 4)
					io.ReadFull(c, b)
					hostPart = net.IP(b).String()
				case 3:
					l := make([]byte, 1)
					io.ReadFull(c, l)
					b := make([]byte, int(l[0]))
					io.ReadFull(c, b)
					hostPart = string(b)
				case 4:
					b := make([]byte, 16)
					io.ReadFull(c, b)
					hostPart = net.IP(b).String()
				}
				p := make([]byte, 2)
				io.ReadFull(c, p)
				port := binary.BigEndian.Uint16(p)
				target, err := net.DialTimeout("tcp", net.JoinHostPort(hostPart, strconv.Itoa(int(port))), 3*time.Second)
				if err != nil {
					c.Write([]byte{5, 5, 0, 1, 0, 0, 0, 0, 0, 0})
					return
				}
				defer target.Close()
				c.Write([]byte{5, 0, 0, 1, 0, 0, 0, 0, 0, 0})
				done := make(chan struct{}, 2)
				go func() { io.Copy(target, c); done <- struct{}{} }()
				go func() { io.Copy(c, target); done <- struct{}{} }()
				<-done
			}(c)
		}
	}()

	c, err := Dial(context.Background(), Options{
		Host: host, Port: targetPort, Username: "lapis", Password: "rahasia123",
		Mode: "PROXY", ProxyType: "socks5", Proxy: ln.Addr().String(),
	}, nil)
	if err != nil {
		t.Fatalf("Dial proxy SOCKS5 gagal: %v", err)
	}
	defer c.Close()
	openEcho(t, c)
}

func TestDialProxyRejected(t *testing.T) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer ln.Close()
	go func() {
		c, err := ln.Accept()
		if err != nil {
			return
		}
		defer c.Close()
		br := bufio.NewReader(c)
		for {
			line, err := br.ReadString('\n')
			if err != nil {
				return
			}
			if line == "\r\n" || line == "\n" {
				break
			}
		}
		io.WriteString(c, "HTTP/1.1 407 Proxy Authentication Required\r\n\r\n")
	}()

	_, err = Dial(context.Background(), Options{
		Host: "127.0.0.1", Port: 443, Username: "lapis", Password: "rahasia123",
		Mode: "PROXY", ProxyType: "http", Proxy: ln.Addr().String(),
	}, nil)
	if err == nil || !strings.Contains(err.Error(), "407") {
		t.Fatalf("proxy 407 harus gagal dengan pesan status, dapat: %v", err)
	}

	// Mode PROXY tanpa alamat proxy.
	if _, err := Dial(context.Background(), Options{
		Host: "127.0.0.1", Port: 443, Username: "lapis", Password: "rahasia123", Mode: "PROXY",
	}, nil); err == nil {
		t.Fatalf("mode PROXY tanpa proxy harus error")
	}
}
