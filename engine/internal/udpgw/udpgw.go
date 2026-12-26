// Package udpgw mengimplementasikan klien protokol badvpn-udpgw di atas
// channel SSH (direct-tcpip).
//
// Framing: setiap paket diawali 2 byte panjang big-endian (packetproto),
// diikuti header udpgw: flags (1 byte), conid (2 byte big-endian), lalu
// alamat tujuan (IPv4 4 byte + port 2 byte, atau IPv6 16 byte + port 2 byte;
// port big-endian) dan data. Paket keepalive hanya berisi header (3 byte).
package udpgw

import (
	"bufio"
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"net"
	"net/netip"
	"strconv"
	"sync"
	"time"

	xssh "golang.org/x/crypto/ssh"
)

const (
	FlagKeepalive byte = 1 << 0
	FlagRebind    byte = 1 << 1
	FlagDNS       byte = 1 << 2
	FlagIPv6      byte = 1 << 3

	headerLen = 3
	maxFrame  = 65535
	// DefaultKeepaliveInterval lebih pendek dari timeout server (20 detik).
	DefaultKeepaliveInterval = 8 * time.Second
)

var ErrClosed = errors.New("udpgw: channel ditutup")

// Packet adalah satu paket udpgw (tanpa prefix panjang).
type Packet struct {
	Flags  byte
	ConnID uint16
	Addr   netip.AddrPort
	Data   []byte
}

// EncodeFrame menambahkan prefix panjang 2 byte big-endian.
func EncodeFrame(body []byte) ([]byte, error) {
	if len(body) > maxFrame {
		return nil, fmt.Errorf("udpgw: paket terlalu besar (%d byte)", len(body))
	}
	out := make([]byte, 2+len(body))
	binary.BigEndian.PutUint16(out[:2], uint16(len(body)))
	copy(out[2:], body)
	return out, nil
}

// EncodePacket mengubah Packet menjadi frame siap kirim.
func EncodePacket(p Packet) ([]byte, error) {
	if p.Flags&FlagKeepalive == 0 {
		if !p.Addr.IsValid() {
			return nil, fmt.Errorf("udpgw: alamat tujuan tidak valid")
		}
		if a := p.Addr.Addr(); !a.Is4() && !a.Is4In6() {
			p.Flags |= FlagIPv6
		}
	}
	body := make([]byte, 0, headerLen+18+len(p.Data))
	body = append(body, p.Flags)
	body = binary.BigEndian.AppendUint16(body, p.ConnID)
	if p.Flags&FlagKeepalive == 0 {
		addr := p.Addr.Addr()
		if addr.Is4() || addr.Is4In6() {
			a4 := addr.Unmap().As4()
			body = append(body, a4[:]...)
			body = binary.BigEndian.AppendUint16(body, p.Addr.Port())
		} else {
			a16 := addr.As16()
			body = append(body, a16[:]...)
			body = binary.BigEndian.AppendUint16(body, p.Addr.Port())
		}
		body = append(body, p.Data...)
	}
	return EncodeFrame(body)
}

// KeepaliveFrame mengembalikan frame keepalive (flags=KEEPALIVE, conid=0).
func KeepaliveFrame() []byte {
	return []byte{0, 3, FlagKeepalive, 0, 0}
}

// WritePacket menulis satu paket ke writer.
func WritePacket(w io.Writer, p Packet) error {
	frame, err := EncodePacket(p)
	if err != nil {
		return err
	}
	_, err = w.Write(frame)
	return err
}

// ReadPacket membaca satu frame dan mem-parse menjadi Packet.
func ReadPacket(r io.Reader) (Packet, error) {
	var lenBuf [2]byte
	if _, err := io.ReadFull(r, lenBuf[:]); err != nil {
		return Packet{}, err
	}
	n := int(binary.BigEndian.Uint16(lenBuf[:]))
	if n < headerLen {
		return Packet{}, fmt.Errorf("udpgw: frame terlalu pendek (%d byte)", n)
	}
	body := make([]byte, n)
	if _, err := io.ReadFull(r, body); err != nil {
		return Packet{}, err
	}
	p := Packet{
		Flags:  body[0],
		ConnID: binary.BigEndian.Uint16(body[1:3]),
	}
	rest := body[3:]
	if p.Flags&FlagKeepalive != 0 {
		return p, nil
	}
	if p.Flags&FlagIPv6 != 0 {
		if len(rest) < 18 {
			return Packet{}, fmt.Errorf("udpgw: alamat IPv6 terpotong")
		}
		var a [16]byte
		copy(a[:], rest[:16])
		port := binary.BigEndian.Uint16(rest[16:18])
		p.Addr = netip.AddrPortFrom(netip.AddrFrom16(a), port)
		p.Data = append([]byte(nil), rest[18:]...)
		return p, nil
	}
	if len(rest) < 6 {
		return Packet{}, fmt.Errorf("udpgw: alamat IPv4 terpotong")
	}
	var a [4]byte
	copy(a[:], rest[:4])
	port := binary.BigEndian.Uint16(rest[4:6])
	p.Addr = netip.AddrPortFrom(netip.AddrFrom4(a), port)
	p.Data = append([]byte(nil), rest[6:]...)
	return p, nil
}

// Client adalah koneksi udpgw di atas satu channel (biasanya channel SSH).
type Client struct {
	rw      io.ReadWriteCloser
	r       *bufio.Reader
	wmu     sync.Mutex
	mu      sync.Mutex
	nextID  uint16
	ids     map[netip.AddrPort]uint16
	closed  chan struct{}
	closeMu sync.Once
}

// NewClient membungkus io.ReadWriteCloser sebagai klien udpgw.
func NewClient(rw io.ReadWriteCloser) *Client {
	return &Client{
		rw:     rw,
		r:      bufio.NewReader(rw),
		nextID: 1,
		ids:    make(map[netip.AddrPort]uint16),
		closed: make(chan struct{}),
	}
}

// OpenViaSSH membuka channel direct-tcpip ke host:port lalu membungkusnya
// sebagai klien udpgw.
func OpenViaSSH(conn *xssh.Client, host string, port int) (*Client, error) {
	if conn == nil {
		return nil, fmt.Errorf("udpgw: koneksi SSH nil")
	}
	if host == "" || port <= 0 || port > 65535 {
		return nil, fmt.Errorf("udpgw: alamat gateway tidak valid")
	}
	payload := directTCPIPPayload(host, port)
	ch, reqs, err := conn.OpenChannel("direct-tcpip", payload)
	if err != nil {
		return nil, fmt.Errorf("udpgw: gagal membuka channel SSH ke %s:%d: %w", host, port, err)
	}
	go xssh.DiscardRequests(reqs)
	return NewClient(ch), nil
}

func directTCPIPPayload(host string, port int) []byte {
	// RFC 4254 direct-tcpip: string host, uint32 port, string orig_host, uint32 orig_port
	out := make([]byte, 0, 4+len(host)+4+9+4)
	out = binary.BigEndian.AppendUint32(out, uint32(len(host)))
	out = append(out, host...)
	out = binary.BigEndian.AppendUint32(out, uint32(port))
	orig := "127.0.0.1"
	out = binary.BigEndian.AppendUint32(out, uint32(len(orig)))
	out = append(out, orig...)
	out = binary.BigEndian.AppendUint32(out, 0)
	return out
}

// Send mengirim datagram UDP ke dst. conid dipakai ulang untuk tujuan yang sama.
func (c *Client) Send(dst netip.AddrPort, data []byte) error {
	if !dst.IsValid() {
		return fmt.Errorf("udpgw: alamat tujuan tidak valid")
	}
	dst = netip.AddrPortFrom(dst.Addr().Unmap(), dst.Port())
	c.mu.Lock()
	id, ok := c.ids[dst]
	if !ok {
		if c.nextID == 0 {
			c.nextID = 1
		}
		id = c.nextID
		c.nextID++
		c.ids[dst] = id
	}
	c.mu.Unlock()
	p := Packet{Flags: 0, ConnID: id, Addr: dst, Data: data}
	frame, err := EncodePacket(p)
	if err != nil {
		return err
	}
	c.wmu.Lock()
	defer c.wmu.Unlock()
	_, err = c.rw.Write(frame)
	return err
}

// SendKeepalive mengirim frame keepalive.
func (c *Client) SendKeepalive() error {
	c.wmu.Lock()
	defer c.wmu.Unlock()
	_, err := c.rw.Write(KeepaliveFrame())
	return err
}

// Receive membaca satu paket dari server udpgw.
func (c *Client) Receive() (Packet, error) {
	return ReadPacket(c.r)
}

// StartKeepalive mengirim keepalive berkala sampai Close dipanggil.
func (c *Client) StartKeepalive(interval time.Duration) {
	if interval <= 0 {
		interval = DefaultKeepaliveInterval
	}
	go func() {
		t := time.NewTicker(interval)
		defer t.Stop()
		for {
			select {
			case <-c.closed:
				return
			case <-t.C:
				if err := c.SendKeepalive(); err != nil {
					return
				}
			}
		}
	}()
}

// Close menutup channel.
func (c *Client) Close() error {
	var err error
	c.closeMu.Do(func() {
		close(c.closed)
		err = c.rw.Close()
	})
	return err
}

// ParseHostPort mem-parse "host:port" dengan port default.
func ParseHostPort(addr string, defaultPort int) (string, int, error) {
	host, portStr, err := net.SplitHostPort(addr)
	if err != nil {
		return addr, defaultPort, nil
	}
	port, err := strconv.Atoi(portStr)
	if err != nil || port <= 0 || port > 65535 {
		return "", 0, fmt.Errorf("udpgw: port tidak valid: %q", portStr)
	}
	return host, port, nil
}
