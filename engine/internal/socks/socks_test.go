package socks

import (
	"bufio"
	"context"
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"net"
	"net/netip"
	"sync"
	"testing"
	"time"
)

// ---- helper protokol SOCKS5 klien untuk test ----

func socksGreeting(t *testing.T, c net.Conn) {
	t.Helper()
	if _, err := c.Write([]byte{5, 1, 0}); err != nil {
		t.Fatal(err)
	}
	resp := make([]byte, 2)
	if _, err := io.ReadFull(c, resp); err != nil {
		t.Fatal(err)
	}
	if resp[0] != 5 || resp[1] != 0 {
		t.Fatalf("greeting reply = %v", resp)
	}
}

func socksRequest(t *testing.T, c net.Conn, cmd byte, host string, port int) (byte, string, int) {
	t.Helper()
	req := []byte{5, cmd, 0}
	ip := net.ParseIP(host)
	if ip4 := ip.To4(); ip4 != nil {
		req = append(req, 1)
		req = append(req, ip4...)
	} else if ip6 := ip.To16(); ip6 != nil {
		req = append(req, 4)
		req = append(req, ip6...)
	} else {
		req = append(req, 3, byte(len(host)))
		req = append(req, host...)
	}
	req = binary.BigEndian.AppendUint16(req, uint16(port))
	if _, err := c.Write(req); err != nil {
		t.Fatal(err)
	}
	return readReply(t, c)
}

func readReply(t *testing.T, c net.Conn) (byte, string, int) {
	t.Helper()
	hdr := make([]byte, 4)
	if _, err := io.ReadFull(c, hdr); err != nil {
		t.Fatal(err)
	}
	if hdr[0] != 5 {
		t.Fatalf("versi reply = %d", hdr[0])
	}
	var host string
	switch hdr[3] {
	case 1:
		b := make([]byte, 4)
		if _, err := io.ReadFull(c, b); err != nil {
			t.Fatal(err)
		}
		host = net.IP(b).String()
	case 4:
		b := make([]byte, 16)
		if _, err := io.ReadFull(c, b); err != nil {
			t.Fatal(err)
		}
		host = net.IP(b).String()
	case 3:
		l := make([]byte, 1)
		io.ReadFull(c, l)
		b := make([]byte, int(l[0]))
		io.ReadFull(c, b)
		host = string(b)
	}
	p := make([]byte, 2)
	if _, err := io.ReadFull(c, p); err != nil {
		t.Fatal(err)
	}
	return hdr[1], host, int(binary.BigEndian.Uint16(p))
}

func startEchoServer(t *testing.T) (string, int, func()) {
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

func TestSocksConnect(t *testing.T) {
	echoHost, echoPort, closeEcho := startEchoServer(t)
	defer closeEcho()

	var dialed string
	srv, err := Listen("127.0.0.1:0", Config{
		Handler: HandlerFunc(func(ctx context.Context, network, addr string) (net.Conn, error) {
			dialed = addr
			return (&net.Dialer{}).DialContext(ctx, "tcp", addr)
		}),
	})
	if err != nil {
		t.Fatal(err)
	}
	defer srv.Close()

	c, err := net.Dial("tcp", srv.Addr().String())
	if err != nil {
		t.Fatal(err)
	}
	defer c.Close()
	_ = c.SetDeadline(time.Now().Add(5 * time.Second))

	socksGreeting(t, c)
	rep, _, _ := socksRequest(t, c, cmdConnect, echoHost, echoPort)
	if rep != repSucceeded {
		t.Fatalf("CONNECT reply = %d", rep)
	}
	if dialed != net.JoinHostPort(echoHost, fmt.Sprint(echoPort)) {
		t.Fatalf("handler dialed %q", dialed)
	}
	if _, err := c.Write([]byte("hello socks")); err != nil {
		t.Fatal(err)
	}
	buf := make([]byte, len("hello socks"))
	if _, err := io.ReadFull(c, buf); err != nil {
		t.Fatal(err)
	}
	if string(buf) != "hello socks" {
		t.Fatalf("echo = %q", buf)
	}
}

func TestSocksConnectFailureAndDomain(t *testing.T) {
	var lastAddr string
	srv, err := Listen("127.0.0.1:0", Config{
		Handler: HandlerFunc(func(ctx context.Context, network, addr string) (net.Conn, error) {
			lastAddr = addr
			return nil, errors.New("ditolak test")
		}),
	})
	if err != nil {
		t.Fatal(err)
	}
	defer srv.Close()

	// Domain name
	c, err := net.Dial("tcp", srv.Addr().String())
	if err != nil {
		t.Fatal(err)
	}
	_ = c.SetDeadline(time.Now().Add(5 * time.Second))
	socksGreeting(t, c)
	rep, _, _ := socksRequest(t, c, cmdConnect, "example.com", 443)
	if rep != repGeneralFailure {
		t.Fatalf("reply = %d, mau general failure", rep)
	}
	if lastAddr != "example.com:443" {
		t.Fatalf("addr = %q", lastAddr)
	}
	c.Close()

	// BIND tidak didukung
	c2, err := net.Dial("tcp", srv.Addr().String())
	if err != nil {
		t.Fatal(err)
	}
	defer c2.Close()
	_ = c2.SetDeadline(time.Now().Add(5 * time.Second))
	socksGreeting(t, c2)
	rep, _, _ = socksRequest(t, c2, cmdBind, "1.2.3.4", 80)
	if rep != repCommandNotSupport {
		t.Fatalf("BIND reply = %d, mau 7", rep)
	}
}

func TestSocksUDPRejectedWhenDisabled(t *testing.T) {
	srv, err := Listen("127.0.0.1:0", Config{
		Handler: HandlerFunc(func(ctx context.Context, network, addr string) (net.Conn, error) {
			return nil, errors.New("tidak dipakai")
		}),
		OpenUDP: nil,
	})
	if err != nil {
		t.Fatal(err)
	}
	defer srv.Close()

	c, err := net.Dial("tcp", srv.Addr().String())
	if err != nil {
		t.Fatal(err)
	}
	defer c.Close()
	_ = c.SetDeadline(time.Now().Add(5 * time.Second))
	socksGreeting(t, c)
	rep, _, _ := socksRequest(t, c, cmdUDPAssociate, "0.0.0.0", 0)
	if rep != repCommandNotSupport {
		t.Fatalf("UDP ASSOCIATE saat UDPGW off harus ditolak (7), dapat %d", rep)
	}
}

type fakeGateway struct {
	mu   sync.Mutex
	sent []struct {
		dst  netip.AddrPort
		data []byte
	}
	sendCh chan struct{}
	recvCh chan struct {
		src  netip.AddrPort
		data []byte
	}
	closed chan struct{}
	once   sync.Once
}

func newFakeGateway() *fakeGateway {
	return &fakeGateway{
		sendCh: make(chan struct{}, 4),
		recvCh: make(chan struct {
			src  netip.AddrPort
			data []byte
		}, 4),
		closed: make(chan struct{}),
	}
}

func (g *fakeGateway) Send(dst netip.AddrPort, data []byte) error {
	g.mu.Lock()
	g.sent = append(g.sent, struct {
		dst  netip.AddrPort
		data []byte
	}{dst, append([]byte(nil), data...)})
	g.mu.Unlock()
	select {
	case g.sendCh <- struct{}{}:
	default:
	}
	return nil
}

func (g *fakeGateway) Receive() (netip.AddrPort, []byte, error) {
	select {
	case r := <-g.recvCh:
		return r.src, r.data, nil
	case <-g.closed:
		return netip.AddrPort{}, nil, errors.New("closed")
	}
}

func (g *fakeGateway) Close() error {
	g.once.Do(func() { close(g.closed) })
	return nil
}

func buildUDPReq(dst netip.AddrPort, data []byte) []byte {
	out := []byte{0, 0, 0, 1}
	a4 := dst.Addr().As4()
	out = append(out, a4[:]...)
	out = binary.BigEndian.AppendUint16(out, dst.Port())
	return append(out, data...)
}

func TestSocksUDPAssociateViaGateway(t *testing.T) {
	gw := newFakeGateway()
	openCalls := 0
	srv, err := Listen("127.0.0.1:0", Config{
		Handler: HandlerFunc(func(ctx context.Context, network, addr string) (net.Conn, error) {
			return nil, errors.New("tidak dipakai")
		}),
		OpenUDP: func() (UDPGateway, error) {
			openCalls++
			return gw, nil
		},
	})
	if err != nil {
		t.Fatal(err)
	}
	defer srv.Close()

	c, err := net.Dial("tcp", srv.Addr().String())
	if err != nil {
		t.Fatal(err)
	}
	defer c.Close()
	_ = c.SetDeadline(time.Now().Add(5 * time.Second))
	socksGreeting(t, c)
	rep, host, port := socksRequest(t, c, cmdUDPAssociate, "0.0.0.0", 0)
	if rep != repSucceeded {
		t.Fatalf("UDP ASSOCIATE reply = %d", rep)
	}
	if openCalls != 1 {
		t.Fatalf("OpenUDP dipanggil %d kali", openCalls)
	}

	udpConn, err := net.DialUDP("udp4", nil, &net.UDPAddr{IP: net.ParseIP(host), Port: port})
	if err != nil {
		t.Fatal(err)
	}
	defer udpConn.Close()
	_ = udpConn.SetDeadline(time.Now().Add(3 * time.Second))

	dst := netip.MustParseAddrPort("1.1.1.1:53")
	if _, err := udpConn.Write(buildUDPReq(dst, []byte("ping-udp"))); err != nil {
		t.Fatal(err)
	}
	select {
	case <-gw.sendCh:
	case <-time.After(2 * time.Second):
		t.Fatalf("gateway tidak menerima datagram")
	}
	gw.mu.Lock()
	sent := gw.sent[0]
	gw.mu.Unlock()
	if sent.dst != dst || string(sent.data) != "ping-udp" {
		t.Fatalf("gateway Send = %+v, data %q", sent.dst, sent.data)
	}

	// Balasan dari gateway harus dibungkus header SOCKS5 UDP.
	gw.recvCh <- struct {
		src  netip.AddrPort
		data []byte
	}{dst, []byte("pong-udp")}

	buf := make([]byte, 2048)
	n, err := udpConn.Read(buf)
	if err != nil {
		t.Fatalf("tidak menerima balasan UDP: %v", err)
	}
	pkt := buf[:n]
	if n < 10 || pkt[0] != 0 || pkt[1] != 0 || pkt[2] != 0 || pkt[3] != 1 {
		t.Fatalf("header UDP reply salah: %x", pkt)
	}
	if net.IP(pkt[4:8]).String() != "1.1.1.1" || binary.BigEndian.Uint16(pkt[8:10]) != 53 {
		t.Fatalf("alamat reply salah: %x", pkt[:10])
	}
	if string(pkt[10:]) != "pong-udp" {
		t.Fatalf("data reply = %q", pkt[10:])
	}

	// Menutup koneksi kontrol TCP menghentikan asosiasi UDP.
	c.Close()
	deadline := time.Now().Add(time.Second)
	for {
		select {
		case <-gw.closed:
			return
		default:
		}
		if time.Now().After(deadline) {
			t.Fatalf("gateway tidak ditutup saat koneksi kontrol ditutup")
		}
		time.Sleep(10 * time.Millisecond)
	}
}

func TestSocksMalformedHandshake(t *testing.T) {
	srv, err := Listen("127.0.0.1:0", Config{})
	if err != nil {
		t.Fatal(err)
	}
	defer srv.Close()

	c, err := net.Dial("tcp", srv.Addr().String())
	if err != nil {
		t.Fatal(err)
	}
	defer c.Close()
	_ = c.SetDeadline(time.Now().Add(3 * time.Second))
	c.Write([]byte{4, 1, 0})
	br := bufio.NewReader(c)
	buf := make([]byte, 8)
	if _, err := br.Read(buf); err == nil {
		t.Fatalf("server harus menutup koneksi untuk versi SOCKS salah")
	}
}
