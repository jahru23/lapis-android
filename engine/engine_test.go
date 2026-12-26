package engine

import (
	"context"
	"crypto/ed25519"
	"crypto/rand"
	"encoding/binary"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/netip"
	"strconv"
	"strings"
	"sync"
	"testing"
	"time"

	xssh "golang.org/x/crypto/ssh"

	"lapis.id/engine/internal/udpgw"
)

// ---- mock SSH server dengan channel direct-tcpip ----

type mockSSH struct {
	host string
	port int
	ln   net.Listener
	wg   sync.WaitGroup
}

func startMockSSH(t *testing.T, user, password string) *mockSSH {
	t.Helper()
	_, priv, err := ed25519.GenerateKey(rand.Reader)
	if err != nil {
		t.Fatal(err)
	}
	signer, err := xssh.NewSignerFromKey(priv)
	if err != nil {
		t.Fatal(err)
	}
	cfg := &xssh.ServerConfig{
		PasswordCallback: func(c xssh.ConnMetadata, pw []byte) (*xssh.Permissions, error) {
			if c.User() == user && string(pw) == password {
				return nil, nil
			}
			return nil, errors.New("auth gagal")
		},
	}
	cfg.AddHostKey(signer)

	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	m := &mockSSH{host: "127.0.0.1", port: ln.Addr().(*net.TCPAddr).Port, ln: ln}
	m.wg.Add(1)
	go func() {
		defer m.wg.Done()
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go m.serve(c, cfg)
		}
	}()
	return m
}

func (m *mockSSH) close() {
	m.ln.Close()
	m.wg.Wait()
}

func (m *mockSSH) serve(conn net.Conn, cfg *xssh.ServerConfig) {
	sc, chans, reqs, err := xssh.NewServerConn(conn, cfg)
	if err != nil {
		conn.Close()
		return
	}
	defer sc.Close()
	go xssh.DiscardRequests(reqs)
	for nc := range chans {
		switch nc.ChannelType() {
		case "direct-tcpip":
			host, port, err := parseDirectTCPIP(nc.ExtraData())
			if err != nil {
				_ = nc.Reject(xssh.ConnectionFailed, "payload salah")
				continue
			}
			target, err := net.DialTimeout("tcp", net.JoinHostPort(host, strconv.Itoa(port)), 3*time.Second)
			if err != nil {
				_ = nc.Reject(xssh.ConnectionFailed, err.Error())
				continue
			}
			ch, chReqs, err := nc.Accept()
			if err != nil {
				target.Close()
				continue
			}
			go xssh.DiscardRequests(chReqs)
			go func() {
				defer ch.Close()
				defer target.Close()
				done := make(chan struct{}, 2)
				go func() {
					_, _ = io.Copy(target, ch)
					if tc, ok := target.(*net.TCPConn); ok {
						_ = tc.CloseWrite()
					}
					done <- struct{}{}
				}()
				go func() {
					_, _ = io.Copy(ch, target)
					_ = ch.CloseWrite()
					done <- struct{}{}
				}()
				<-done
				<-done
			}()
		case "session":
			ch, chReqs, err := nc.Accept()
			if err != nil {
				continue
			}
			go xssh.DiscardRequests(chReqs)
			go func() {
				defer ch.Close()
				_, _ = io.Copy(ch, ch)
			}()
		default:
			_ = nc.Reject(xssh.UnknownChannelType, "tidak didukung")
		}
	}
}

func parseDirectTCPIP(payload []byte) (string, int, error) {
	if len(payload) < 4 {
		return "", 0, errors.New("payload pendek")
	}
	l := int(binary.BigEndian.Uint32(payload[:4]))
	pos := 4
	if len(payload) < pos+l+4 {
		return "", 0, errors.New("payload pendek")
	}
	host := string(payload[pos : pos+l])
	pos += l
	port := int(binary.BigEndian.Uint32(payload[pos : pos+4]))
	return host, port, nil
}

// ---- mock udpgw server ----

type mockUDPGW struct {
	port int
	ln   net.Listener
	wg   sync.WaitGroup
	mu   sync.Mutex
	got  [][]byte
}

func startMockUDPGW(t *testing.T) *mockUDPGW {
	t.Helper()
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	m := &mockUDPGW{port: ln.Addr().(*net.TCPAddr).Port, ln: ln}
	m.wg.Add(1)
	go func() {
		defer m.wg.Done()
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go func(c net.Conn) {
				defer c.Close()
				for {
					p, err := udpgw.ReadPacket(c)
					if err != nil {
						return
					}
					if p.Flags&udpgw.FlagKeepalive != 0 {
						continue
					}
					m.mu.Lock()
					m.got = append(m.got, append([]byte(nil), p.Data...))
					m.mu.Unlock()
					reply := udpgw.Packet{
						Flags:  0,
						ConnID: p.ConnID,
						Addr:   p.Addr,
						Data:   append([]byte("gw:"), p.Data...),
					}
					if err := udpgw.WritePacket(c, reply); err != nil {
						return
					}
				}
			}(c)
		}
	}()
	return m
}

func (m *mockUDPGW) close() {
	m.ln.Close()
	m.wg.Wait()
}

// ---- mock TCP echo ----

func startEcho(t *testing.T) (string, int, func()) {
	t.Helper()
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	go func() {
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			go func(c net.Conn) {
				defer c.Close()
				io.Copy(c, c)
			}(c)
		}
	}()
	a := ln.Addr().(*net.TCPAddr)
	return "127.0.0.1", a.Port, func() { ln.Close() }
}

// ---- helper SOCKS5 klien ----

func socks5ConnectEcho(t *testing.T, socksAddr, host string, port int, msg string) {
	t.Helper()
	c, err := net.DialTimeout("tcp", socksAddr, 3*time.Second)
	if err != nil {
		t.Fatalf("gagal konek ke SOCKS %s: %v", socksAddr, err)
	}
	defer c.Close()
	_ = c.SetDeadline(time.Now().Add(5 * time.Second))
	if _, err := c.Write([]byte{5, 1, 0}); err != nil {
		t.Fatal(err)
	}
	resp := make([]byte, 2)
	if _, err := io.ReadFull(c, resp); err != nil || resp[1] != 0 {
		t.Fatalf("greeting gagal: %v %v", resp, err)
	}
	req := []byte{5, 1, 0, 1}
	req = append(req, net.ParseIP(host).To4()...)
	req = binary.BigEndian.AppendUint16(req, uint16(port))
	if _, err := c.Write(req); err != nil {
		t.Fatal(err)
	}
	rep := make([]byte, 10)
	if _, err := io.ReadFull(c, rep); err != nil {
		t.Fatalf("reply CONNECT terputus: %v", err)
	}
	if rep[1] != 0 {
		t.Fatalf("CONNECT ditolak: kode %d", rep[1])
	}
	if _, err := c.Write([]byte(msg)); err != nil {
		t.Fatal(err)
	}
	buf := make([]byte, len(msg))
	if _, err := io.ReadFull(c, buf); err != nil {
		t.Fatalf("echo gagal: %v", err)
	}
	if string(buf) != msg {
		t.Fatalf("echo = %q, mau %q", buf, msg)
	}
}

func socks5UDPAssociate(t *testing.T, socksAddr string) (rep byte, udpAddr *net.UDPAddr, ctrl net.Conn) {
	t.Helper()
	c, err := net.DialTimeout("tcp", socksAddr, 3*time.Second)
	if err != nil {
		t.Fatalf("konek SOCKS gagal: %v", err)
	}
	_ = c.SetDeadline(time.Now().Add(5 * time.Second))
	c.Write([]byte{5, 1, 0})
	resp := make([]byte, 2)
	if _, err := io.ReadFull(c, resp); err != nil {
		t.Fatal(err)
	}
	req := []byte{5, 3, 0, 1, 0, 0, 0, 0, 0, 0}
	if _, err := c.Write(req); err != nil {
		t.Fatal(err)
	}
	hdr := make([]byte, 10)
	if _, err := io.ReadFull(c, hdr); err != nil {
		t.Fatal(err)
	}
	port := binary.BigEndian.Uint16(hdr[8:10])
	ip := net.IP(hdr[4:8])
	return hdr[1], &net.UDPAddr{IP: ip, Port: int(port)}, c
}

func buildUDPRequest(dst netip.AddrPort, data []byte) []byte {
	out := []byte{0, 0, 0, 1}
	a4 := dst.Addr().As4()
	out = append(out, a4[:]...)
	out = binary.BigEndian.AppendUint16(out, dst.Port())
	return append(out, data...)
}

type logSink struct {
	mu      sync.Mutex
	entries []string
}

func (l *logSink) logf(level, tag, msg string) {
	l.mu.Lock()
	defer l.mu.Unlock()
	l.entries = append(l.entries, level+" "+tag+" "+msg)
}

func (l *logSink) all() string {
	l.mu.Lock()
	defer l.mu.Unlock()
	return strings.Join(l.entries, "\n")
}

func TestEngineSSHDirectOverSOCKS(t *testing.T) {
	sshSrv := startMockSSH(t, "lapis", "rahasia123")
	defer sshSrv.close()
	echoHost, echoPort, closeEcho := startEcho(t)
	defer closeEcho()

	profileJSON := fmt.Sprintf(`{"id":"sg-inject","name":"SG Inject","type":"SSH","host":%q,"port":%d,"username":"lapis","password":"rahasia123","mode":"DIRECT","proxyType":"http","proxy":""}`, sshSrv.host, sshSrv.port)
	settingsJSON := `{"proxyType":"http","proxyDefault":"127.0.0.1:8080","udpgwEnabled":false}`

	sink := &logSink{}
	e := New()
	if err := e.Start(profileJSON, settingsJSON, 0, sink.logf); err != nil {
		t.Fatalf("Start gagal: %v", err)
	}
	addr := e.SocksAddr()
	if !strings.HasPrefix(addr, "127.0.0.1:") {
		t.Fatalf("SocksAddr = %q", addr)
	}
	socks5ConnectEcho(t, addr, echoHost, echoPort, "halo-lapis")

	// UDP harus ditolak saat UDPGW nonaktif.
	rep, _, ctrl := socks5UDPAssociate(t, addr)
	ctrl.Close()
	if rep != 7 {
		t.Fatalf("UDP ASSOCIATE saat UDPGW nonaktif harus ditolak (7), dapat %d", rep)
	}

	logs := sink.all()
	if strings.Contains(logs, "rahasia123") {
		t.Fatalf("log membocorkan password:\n%s", logs)
	}

	if err := e.Stop(); err != nil {
		t.Fatal(err)
	}
	if _, err := net.DialTimeout("tcp", addr, 300*time.Millisecond); err == nil {
		t.Fatalf("SOCKS masih menerima koneksi setelah Stop")
	}
	// Stop idempoten.
	if err := e.Stop(); err != nil {
		t.Fatal(err)
	}
}

func TestEngineSSHUDPGW(t *testing.T) {
	sshSrv := startMockSSH(t, "lapis", "rahasia123")
	defer sshSrv.close()
	gw := startMockUDPGW(t)
	defer gw.close()

	profileJSON := fmt.Sprintf(`{"id":"sg-inject","name":"SG Inject","type":"SSH","host":%q,"port":%d,"username":"lapis","password":"rahasia123","mode":"DIRECT"}`, sshSrv.host, sshSrv.port)
	settingsJSON := fmt.Sprintf(`{"udpgwEnabled":true,"udpgwHost":"127.0.0.1","udpgwPort":%d}`, gw.port)

	sink := &logSink{}
	e := New()
	if err := e.Start(profileJSON, settingsJSON, 0, sink.logf); err != nil {
		t.Fatalf("Start gagal: %v", err)
	}
	defer e.Stop()

	rep, udpAddr, ctrl := socks5UDPAssociate(t, e.SocksAddr())
	if rep != 0 {
		t.Fatalf("UDP ASSOCIATE reply = %d", rep)
	}
	defer ctrl.Close()

	udpConn, err := net.DialUDP("udp4", nil, udpAddr)
	if err != nil {
		t.Fatal(err)
	}
	defer udpConn.Close()
	_ = udpConn.SetDeadline(time.Now().Add(4 * time.Second))

	dst := netip.MustParseAddrPort("1.2.3.4:5353")
	if _, err := udpConn.Write(buildUDPRequest(dst, []byte("ping"))); err != nil {
		t.Fatal(err)
	}
	buf := make([]byte, 2048)
	n, err := udpConn.Read(buf)
	if err != nil {
		t.Fatalf("tidak menerima balasan UDP via UDPGW: %v\nlog:\n%s", err, sink.all())
	}
	pkt := buf[:n]
	if n < 10 || pkt[3] != 1 {
		t.Fatalf("header UDP reply salah: %x", pkt)
	}
	gotAddr := netip.AddrPortFrom(netip.AddrFrom4([4]byte{pkt[4], pkt[5], pkt[6], pkt[7]}), binary.BigEndian.Uint16(pkt[8:10]))
	if gotAddr != dst {
		t.Fatalf("alamat reply = %v, mau %v", gotAddr, dst)
	}
	if string(pkt[10:]) != "gw:ping" {
		t.Fatalf("data reply = %q", pkt[10:])
	}
	if strings.Contains(sink.all(), "rahasia123") {
		t.Fatalf("log membocorkan password")
	}
}

func TestEngineXrayStartStop(t *testing.T) {
	p := DefaultProfile()
	p.ID = "sg-xray"
	p.Name = "SG Xray"
	p.Type = "XRAY"
	p.Address = "example.com"
	p.Port = 443
	p.Protocol = "VLESS"
	p.UUID = "8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01"
	p.Network = "WS"
	p.Host = "example.com"
	p.Path = "/ws"
	p.Security = "TLS"
	p.SNI = "example.com"

	sink := &logSink{}
	e := New()
	if err := e.StartProfile(p, DefaultSettings(), 0, sink.logf); err != nil {
		t.Fatalf("StartProfile Xray gagal: %v", err)
	}
	addr := e.SocksAddr()
	if addr == "" {
		t.Fatalf("SocksAddr kosong")
	}
	c, err := net.DialTimeout("tcp", addr, 2*time.Second)
	if err != nil {
		t.Fatalf("SOCKS Xray tidak menerima koneksi: %v", err)
	}
	c.Close()
	if strings.Contains(sink.all(), p.UUID) {
		t.Fatalf("log membocorkan UUID:\n%s", sink.all())
	}
	if err := e.Stop(); err != nil {
		t.Fatal(err)
	}
}

func TestEngineStartErrors(t *testing.T) {
	e := New()
	if err := e.Start("{bukan json", "{}", 0, nil); err == nil {
		t.Fatalf("profil JSON rusak harus error")
	}
	if err := e.Start(`{"type":"SSH","host":"127.0.0.1","port":1,"username":"u","password":"p"}`, "{rusak", 0, nil); err == nil {
		t.Fatalf("settings JSON rusak harus error")
	}
	// Gagal konek (port tertutup) harus mengembalikan error dan tidak stuck running.
	ln, _ := net.Listen("tcp", "127.0.0.1:0")
	port := ln.Addr().(*net.TCPAddr).Port
	ln.Close()
	err := e.Start(fmt.Sprintf(`{"type":"SSH","host":"127.0.0.1","port":%d,"username":"u","password":"p","mode":"DIRECT"}`, port), "{}", 0, nil)
	if err == nil {
		t.Fatalf("koneksi ke port tertutup harus gagal")
	}
	// Setelah gagal, engine bisa dipakai lagi (tidak stuck).
	if err := e.Start(`{"type":"XRAY","address":"","port":443,"protocol":"VLESS","uuid":"x"}`, "{}", 0, nil); err == nil {
		t.Fatalf("profil Xray tanpa alamat harus gagal")
	}
}

func TestPublicWrappers(t *testing.T) {
	if got := ExpandPayload("CONNECT [host_port] [crlf]", "a.test", 443); got != "CONNECT a.test:443 \r\n" {
		t.Fatalf("ExpandPayload = %q", got)
	}
	p := DefaultProfile()
	p.Address = "a.test"
	p.Port = 443
	p.Protocol = "VLESS"
	p.UUID = "11111111-2222-3333-4444-555555555555"
	b, err := BuildXrayConfig(p, DefaultSettings(), 1080)
	if err != nil {
		t.Fatal(err)
	}
	var m map[string]any
	if err := json.Unmarshal(b, &m); err != nil {
		t.Fatal(err)
	}
	// DialSSH wrapper: koneksi ke port tertutup harus error.
	ln, _ := net.Listen("tcp", "127.0.0.1:0")
	port := ln.Addr().(*net.TCPAddr).Port
	ln.Close()
	sp := Profile{Type: "SSH", Host: "127.0.0.1", Port: port, Username: "u", Password: "p", Mode: "DIRECT"}
	if _, err := DialSSH(context.Background(), sp, DefaultSettings(), nil); err == nil {
		t.Fatalf("DialSSH ke port tertutup harus error")
	}
}
