// Package socks mengimplementasikan server SOCKS5 lokal untuk engine.
// TCP CONNECT diteruskan ke Handler; UDP ASSOCIATE ditolak kecuali gateway
// UDP (udpgw) dikonfigurasi.
package socks

import (
	"context"
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"net"
	"net/netip"
	"strconv"
	"sync"
	"syscall"
	"time"
)

const (
	cmdConnect      = 1
	cmdBind         = 2
	cmdUDPAssociate = 3

	repSucceeded         = 0x00
	repGeneralFailure    = 0x01
	repCommandNotSupport = 0x07
)

// Handler membuka koneksi TCP ke tujuan atas nama klien.
type Handler interface {
	Dial(ctx context.Context, network, addr string) (net.Conn, error)
}

// HandlerFunc mengadaptasi fungsi menjadi Handler.
type HandlerFunc func(ctx context.Context, network, addr string) (net.Conn, error)

func (f HandlerFunc) Dial(ctx context.Context, network, addr string) (net.Conn, error) {
	return f(ctx, network, addr)
}

// UDPGateway adalah abstraksi klien udpgw untuk relay UDP.
type UDPGateway interface {
	Send(dst netip.AddrPort, data []byte) error
	Receive() (netip.AddrPort, []byte, error)
	Close() error
}

// Config mengatur server SOCKS5.
type Config struct {
	Handler Handler
	// OpenUDP nil berarti UDP ASSOCIATE ditolak (UDPGW nonaktif).
	OpenUDP func() (UDPGateway, error)
	Logf    func(format string, args ...any)
}

// Server adalah server SOCKS5 lokal.
type Server struct {
	cfg  Config
	ln   net.Listener
	done chan struct{}

	mu        sync.Mutex
	conns     map[net.Conn]struct{}
	closed    bool
	wg        sync.WaitGroup
	closeOnce sync.Once
}

// Listen membuka listener TCP dan menjalankan server di goroutine.
func Listen(addr string, cfg Config) (*Server, error) {
	ln, err := net.Listen("tcp", addr)
	if err != nil {
		return nil, fmt.Errorf("socks: gagal mendengarkan di %s: %w", addr, err)
	}
	s := &Server{
		cfg:   cfg,
		ln:    ln,
		done:  make(chan struct{}),
		conns: make(map[net.Conn]struct{}),
	}
	s.wg.Add(1)
	go s.acceptLoop()
	return s, nil
}

// Addr mengembalikan alamat listener sebenarnya.
func (s *Server) Addr() net.Addr {
	return s.ln.Addr()
}

// Done ditutup saat server berhenti menerima koneksi.
func (s *Server) Done() <-chan struct{} {
	return s.done
}

func (s *Server) logf(format string, args ...any) {
	if s.cfg.Logf != nil {
		s.cfg.Logf(format, args...)
	}
}

func (s *Server) acceptLoop() {
	defer s.wg.Done()
	defer close(s.done)
	for {
		c, err := s.ln.Accept()
		if err != nil {
			s.mu.Lock()
			closed := s.closed
			s.mu.Unlock()
			if closed {
				return
			}
			if ne, ok := err.(net.Error); ok && ne.Temporary() {
				continue
			}
			return
		}
		s.track(c)
		s.wg.Add(1)
		go func() {
			defer s.wg.Done()
			defer s.untrack(c)
			s.handleConn(c)
		}()
	}
}

func (s *Server) track(c net.Conn) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.closed {
		c.Close()
		return
	}
	s.conns[c] = struct{}{}
}

func (s *Server) untrack(c net.Conn) {
	s.mu.Lock()
	delete(s.conns, c)
	s.mu.Unlock()
	c.Close()
}

// Close menghentikan server dan menutup semua koneksi.
func (s *Server) Close() error {
	var err error
	s.closeOnce.Do(func() {
		s.mu.Lock()
		s.closed = true
		conns := make([]net.Conn, 0, len(s.conns))
		for c := range s.conns {
			conns = append(conns, c)
		}
		s.mu.Unlock()
		err = s.ln.Close()
		for _, c := range conns {
			c.Close()
		}
	})
	s.wg.Wait()
	return err
}

func (s *Server) handleConn(c net.Conn) {
	defer c.Close()
	_ = c.SetDeadline(time.Now().Add(30 * time.Second))

	// Greeting
	hdr := make([]byte, 2)
	if _, err := io.ReadFull(c, hdr); err != nil {
		return
	}
	if hdr[0] != 5 {
		return
	}
	methods := make([]byte, int(hdr[1]))
	if _, err := io.ReadFull(c, methods); err != nil {
		return
	}
	if _, err := c.Write([]byte{5, 0}); err != nil {
		return
	}

	// Request
	req := make([]byte, 4)
	if _, err := io.ReadFull(c, req); err != nil {
		return
	}
	if req[0] != 5 {
		return
	}
	cmd := req[1]
	host, err := readAddr(c, req[3])
	if err != nil {
		writeReply(c, repGeneralFailure, netip.AddrPort{})
		return
	}
	portBuf := make([]byte, 2)
	if _, err := io.ReadFull(c, portBuf); err != nil {
		return
	}
	port := binary.BigEndian.Uint16(portBuf)
	dest := net.JoinHostPort(host, strconv.Itoa(int(port)))

	switch cmd {
	case cmdConnect:
		_ = c.SetDeadline(time.Time{})
		s.handleConnect(c, dest)
	case cmdUDPAssociate:
		_ = c.SetDeadline(time.Time{})
		s.handleUDPAssociate(c)
	case cmdBind:
		writeReply(c, repCommandNotSupport, netip.AddrPort{})
	default:
		writeReply(c, repCommandNotSupport, netip.AddrPort{})
	}
}

func readAddr(r io.Reader, atyp byte) (string, error) {
	switch atyp {
	case 1:
		b := make([]byte, 4)
		if _, err := io.ReadFull(r, b); err != nil {
			return "", err
		}
		return net.IP(b).String(), nil
	case 3:
		l := make([]byte, 1)
		if _, err := io.ReadFull(r, l); err != nil {
			return "", err
		}
		b := make([]byte, int(l[0]))
		if _, err := io.ReadFull(r, b); err != nil {
			return "", err
		}
		return string(b), nil
	case 4:
		b := make([]byte, 16)
		if _, err := io.ReadFull(r, b); err != nil {
			return "", err
		}
		return net.IP(b).String(), nil
	default:
		return "", fmt.Errorf("socks: tipe alamat tidak dikenal %d", atyp)
	}
}

func writeReply(w io.Writer, rep byte, addr netip.AddrPort) error {
	buf := []byte{5, rep, 0}
	if addr.IsValid() {
		a := addr.Addr().Unmap()
		if a.Is4() {
			b4 := a.As4()
			buf = append(buf, 1)
			buf = append(buf, b4[:]...)
		} else {
			b16 := a.As16()
			buf = append(buf, 4)
			buf = append(buf, b16[:]...)
		}
		buf = binary.BigEndian.AppendUint16(buf, addr.Port())
	} else {
		buf = append(buf, 1, 0, 0, 0, 0, 0, 0)
	}
	_, err := w.Write(buf)
	return err
}

func replyCodeForError(err error) byte {
	if err == nil {
		return repSucceeded
	}
	if errors.Is(err, syscall.ECONNREFUSED) {
		return 0x05
	}
	var ne net.Error
	if errors.As(err, &ne) && ne.Timeout() {
		return 0x06
	}
	return repGeneralFailure
}

func (s *Server) handleConnect(client net.Conn, dest string) {
	if s.cfg.Handler == nil {
		writeReply(client, repGeneralFailure, netip.AddrPort{})
		return
	}
	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	remote, err := s.cfg.Handler.Dial(ctx, "tcp", dest)
	cancel()
	if err != nil {
		s.logf("SOCKS CONNECT %s gagal: %v", dest, err)
		writeReply(client, replyCodeForError(err), netip.AddrPort{})
		return
	}
	defer remote.Close()
	if err := writeReply(client, repSucceeded, netip.AddrPort{}); err != nil {
		return
	}
	pipeBoth(client, remote)
}

func pipeBoth(a, b net.Conn) {
	done := make(chan struct{}, 2)
	go func() {
		_, _ = io.Copy(b, a)
		if cw, ok := b.(interface{ CloseWrite() error }); ok {
			_ = cw.CloseWrite()
		} else {
			_ = b.Close()
		}
		done <- struct{}{}
	}()
	go func() {
		_, _ = io.Copy(a, b)
		if cw, ok := a.(interface{ CloseWrite() error }); ok {
			_ = cw.CloseWrite()
		} else {
			_ = a.Close()
		}
		done <- struct{}{}
	}()
	<-done
	<-done
}

func (s *Server) handleUDPAssociate(c net.Conn) {
	if s.cfg.OpenUDP == nil {
		s.logf("SOCKS UDP ASSOCIATE ditolak: UDPGW nonaktif")
		writeReply(c, repCommandNotSupport, netip.AddrPort{})
		return
	}
	gw, err := s.cfg.OpenUDP()
	if err != nil {
		s.logf("SOCKS UDP ASSOCIATE gagal membuka UDPGW: %v", err)
		writeReply(c, repGeneralFailure, netip.AddrPort{})
		return
	}
	defer gw.Close()
	udpConn, err := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1), Port: 0})
	if err != nil {
		writeReply(c, repGeneralFailure, netip.AddrPort{})
		return
	}
	defer udpConn.Close()
	local, _ := udpConn.LocalAddr().(*net.UDPAddr)
	localAP := netip.AddrPortFrom(netip.AddrFrom4([4]byte{127, 0, 0, 1}), uint16(local.Port))
	if err := writeReply(c, repSucceeded, localAP); err != nil {
		return
	}

	// Kontrol TCP: selesai saat klien menutup koneksi kontrol.
	controlClosed := make(chan struct{})
	go func() {
		_, _ = io.Copy(io.Discard, c)
		close(controlClosed)
	}()

	var clientMu sync.Mutex
	var clientAddr *net.UDPAddr
	done := make(chan struct{})
	var doneOnce sync.Once
	stop := func() { doneOnce.Do(func() { close(done) }) }

	// UDP klien -> udpgw
	go func() {
		defer stop()
		buf := make([]byte, 65535)
		for {
			n, from, err := udpConn.ReadFromUDP(buf)
			if err != nil {
				return
			}
			dst, data, err := parseUDPRequest(buf[:n])
			if err != nil {
				continue
			}
			clientMu.Lock()
			clientAddr = from
			clientMu.Unlock()
			if err := gw.Send(dst, data); err != nil {
				s.logf("UDPGW kirim gagal: %v", err)
				return
			}
		}
	}()

	// udpgw -> UDP klien
	go func() {
		defer stop()
		for {
			src, data, err := gw.Receive()
			if err != nil {
				return
			}
			clientMu.Lock()
			to := clientAddr
			clientMu.Unlock()
			if to == nil {
				continue
			}
			pkt, err := buildUDPResponse(src, data)
			if err != nil {
				continue
			}
			if _, err := udpConn.WriteToUDP(pkt, to); err != nil {
				return
			}
		}
	}()

	select {
	case <-done:
	case <-controlClosed:
	}
}

func parseUDPRequest(pkt []byte) (netip.AddrPort, []byte, error) {
	if len(pkt) < 4 {
		return netip.AddrPort{}, nil, fmt.Errorf("paket UDP terlalu pendek")
	}
	if pkt[2] != 0 {
		// FRAG tidak didukung
		return netip.AddrPort{}, nil, fmt.Errorf("fragmentasi UDP tidak didukung")
	}
	atyp := pkt[3]
	pos := 4
	var addr netip.Addr
	switch atyp {
	case 1:
		if len(pkt) < pos+4+2 {
			return netip.AddrPort{}, nil, fmt.Errorf("paket UDP IPv4 terpotong")
		}
		var a [4]byte
		copy(a[:], pkt[pos:pos+4])
		addr = netip.AddrFrom4(a)
		pos += 4
	case 4:
		if len(pkt) < pos+16+2 {
			return netip.AddrPort{}, nil, fmt.Errorf("paket UDP IPv6 terpotong")
		}
		var a [16]byte
		copy(a[:], pkt[pos:pos+16])
		addr = netip.AddrFrom16(a)
		pos += 16
	case 3:
		if len(pkt) < pos+1 {
			return netip.AddrPort{}, nil, fmt.Errorf("paket UDP domain terpotong")
		}
		l := int(pkt[pos])
		pos++
		if len(pkt) < pos+l+2 {
			return netip.AddrPort{}, nil, fmt.Errorf("paket UDP domain terpotong")
		}
		domain := string(pkt[pos : pos+l])
		pos += l
		ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
		ips, err := net.DefaultResolver.LookupNetIP(ctx, "ip", domain)
		cancel()
		if err != nil || len(ips) == 0 {
			return netip.AddrPort{}, nil, fmt.Errorf("gagal resolve domain UDP %q", domain)
		}
		addr = ips[0].Unmap()
	default:
		return netip.AddrPort{}, nil, fmt.Errorf("tipe alamat UDP tidak dikenal")
	}
	if len(pkt) < pos+2 {
		return netip.AddrPort{}, nil, fmt.Errorf("paket UDP port terpotong")
	}
	port := binary.BigEndian.Uint16(pkt[pos : pos+2])
	pos += 2
	if addr.Is4In6() {
		addr = addr.Unmap()
	}
	return netip.AddrPortFrom(addr, port), pkt[pos:], nil
}

func buildUDPResponse(src netip.AddrPort, data []byte) ([]byte, error) {
	addr := src.Addr().Unmap()
	if !addr.IsValid() {
		return nil, fmt.Errorf("alamat sumber tidak valid")
	}
	out := make([]byte, 0, 4+18+len(data))
	out = append(out, 0, 0, 0)
	if addr.Is4() {
		a4 := addr.As4()
		out = append(out, 1)
		out = append(out, a4[:]...)
	} else {
		a16 := addr.As16()
		out = append(out, 4)
		out = append(out, a16[:]...)
	}
	out = binary.BigEndian.AppendUint16(out, src.Port())
	out = append(out, data...)
	return out, nil
}
