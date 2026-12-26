package udpgw

import (
	"bytes"
	"io"
	"net"
	"net/netip"
	"sync"
	"testing"
	"time"
)

func TestKeepaliveFrame(t *testing.T) {
	got := KeepaliveFrame()
	want := []byte{0x00, 0x03, 0x01, 0x00, 0x00}
	if !bytes.Equal(got, want) {
		t.Fatalf("keepalive frame = %x, mau %x", got, want)
	}
	p, err := ReadPacket(bytes.NewReader(got))
	if err != nil {
		t.Fatal(err)
	}
	if p.Flags != FlagKeepalive || p.ConnID != 0 {
		t.Fatalf("keepalive parse salah: %+v", p)
	}
}

func TestEncodeIPv4Datagram(t *testing.T) {
	dst := netip.MustParseAddrPort("1.2.3.4:53")
	frame, err := EncodePacket(Packet{Flags: 0, ConnID: 0x1234, Addr: dst, Data: []byte("hi")})
	if err != nil {
		t.Fatal(err)
	}
	// len = 3 header + 4 ip + 2 port + 2 data = 11 = 0x000b
	want := []byte{0x00, 0x0b, 0x00, 0x12, 0x34, 1, 2, 3, 4, 0x00, 0x35, 'h', 'i'}
	if !bytes.Equal(frame, want) {
		t.Fatalf("frame = %x, mau %x", frame, want)
	}
	p, err := ReadPacket(bytes.NewReader(frame))
	if err != nil {
		t.Fatal(err)
	}
	if p.Flags != 0 || p.ConnID != 0x1234 || p.Addr != dst || string(p.Data) != "hi" {
		t.Fatalf("parse salah: %+v", p)
	}
}

func TestEncodeIPv6Datagram(t *testing.T) {
	dst := netip.MustParseAddrPort("[2001:db8::1]:443")
	frame, err := EncodePacket(Packet{Flags: FlagRebind, ConnID: 7, Addr: dst, Data: []byte("xyz")})
	if err != nil {
		t.Fatal(err)
	}
	p, err := ReadPacket(bytes.NewReader(frame))
	if err != nil {
		t.Fatal(err)
	}
	if p.Flags != FlagRebind|FlagIPv6 || p.ConnID != 7 || p.Addr != dst || string(p.Data) != "xyz" {
		t.Fatalf("parse IPv6 salah: %+v", p)
	}
}

func tcpPair(t *testing.T) (net.Conn, net.Conn) {
	t.Helper()
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer ln.Close()
	type res struct {
		c   net.Conn
		err error
	}
	ch := make(chan res, 1)
	go func() {
		c, err := ln.Accept()
		ch <- res{c, err}
	}()
	client, err := net.Dial("tcp", ln.Addr().String())
	if err != nil {
		t.Fatal(err)
	}
	r := <-ch
	if r.err != nil {
		t.Fatal(r.err)
	}
	return client, r.c
}

func TestClientSendReceiveAndKeepalive(t *testing.T) {
	clientConn, serverConn := tcpPair(t)
	defer serverConn.Close()
	client := NewClient(clientConn)
	defer client.Close()

	var mu sync.Mutex
	var received []Packet
	serverDone := make(chan struct{})
	go func() {
		defer close(serverDone)
		for {
			p, err := ReadPacket(serverConn)
			if err != nil {
				return
			}
			mu.Lock()
			received = append(received, p)
			mu.Unlock()
			if p.Flags&FlagKeepalive == 0 {
				reply := Packet{Flags: 0, ConnID: p.ConnID, Addr: p.Addr, Data: append([]byte("echo:"), p.Data...)}
				if err := WritePacket(serverConn, reply); err != nil {
					return
				}
			}
		}
	}()

	dst := netip.MustParseAddrPort("8.8.8.8:53")
	if err := client.Send(dst, []byte("query")); err != nil {
		t.Fatal(err)
	}
	if err := client.Send(dst, []byte("query2")); err != nil {
		t.Fatal(err)
	}
	client.StartKeepalive(15 * time.Millisecond)

	// Balasan pertama
	p, err := client.Receive()
	if err != nil {
		t.Fatal(err)
	}
	if p.Addr != dst || string(p.Data) != "echo:query" {
		t.Fatalf("balasan pertama salah: %+v", p)
	}
	p, err = client.Receive()
	if err != nil {
		t.Fatal(err)
	}
	if p.Addr != dst || string(p.Data) != "echo:query2" {
		t.Fatalf("balasan kedua salah: %+v", p)
	}

	deadline := time.Now().Add(time.Second)
	for {
		mu.Lock()
		var ka int
		for _, r := range received {
			if r.Flags&FlagKeepalive != 0 {
				ka++
			}
		}
		mu.Unlock()
		if ka >= 2 {
			break
		}
		if time.Now().After(deadline) {
			t.Fatalf("keepalive tidak terkirim berkala")
		}
		time.Sleep(5 * time.Millisecond)
	}

	// conid harus dipakai ulang untuk tujuan yang sama.
	mu.Lock()
	var ids []uint16
	for _, r := range received {
		if r.Flags&FlagKeepalive == 0 {
			ids = append(ids, r.ConnID)
		}
	}
	mu.Unlock()
	if len(ids) < 2 || ids[0] != ids[1] || ids[0] == 0 {
		t.Fatalf("conid tidak konsisten: %v", ids)
	}

	client.Close()
	select {
	case <-serverDone:
	case <-time.After(time.Second):
		t.Fatalf("server tidak berhenti setelah close")
	}
}

func TestReadPacketErrors(t *testing.T) {
	if _, err := ReadPacket(bytes.NewReader([]byte{0, 2, 1, 0})); err == nil {
		t.Fatalf("frame pendek harus error")
	}
	if _, err := ReadPacket(bytes.NewReader([]byte{0, 4, 0, 0, 1, 1})); err == nil {
		t.Fatalf("alamat terpotong harus error")
	}
	if _, err := ReadPacket(bytes.NewReader([]byte{0, 3})); err == nil {
		t.Fatalf("EOF harus error")
	} else if err != io.ErrUnexpectedEOF && err != io.EOF {
		// io.ReadFull mengembalikan ErrUnexpectedEOF
		t.Logf("err = %v", err)
	}
	if _, err := EncodePacket(Packet{Flags: 0, ConnID: 1, Addr: netip.AddrPort{}, Data: nil}); err == nil {
		t.Fatalf("alamat invalid harus error")
	}
}
