// Package engine adalah API high-level Lapis core: Xray-core + SSH + UDPGW +
// server SOCKS5 lokal. Dipakai oleh CLI dan pembungkus gomobile.
package engine

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"net"
	"net/netip"
	"strings"
	"sync"
	"time"

	"github.com/xtls/xray-core/core"
	"github.com/xtls/xray-core/infra/conf/serial"
	_ "github.com/xtls/xray-core/main/distro/all"
	xssh "golang.org/x/crypto/ssh"

	"lapis.id/engine/internal/config"
	"lapis.id/engine/internal/model"
	"lapis.id/engine/internal/payload"
	"lapis.id/engine/internal/socks"
	"lapis.id/engine/internal/ssh"
	"lapis.id/engine/internal/udpgw"
)

// Tipe publik (alias dari model internal).
type (
	Profile  = model.Profile
	Settings = model.Settings
	DialFunc = sshdial.DialFunc
)

const (
	DefaultPayload = model.DefaultPayload

	LevelInfo  = "INFO"
	LevelOK    = "OK"
	LevelWarn  = "WARN"
	LevelError = "ERROR"
)

// LogFunc menerima log engine. Pesan tidak pernah memuat password, UUID, atau
// isi payload.
type LogFunc func(level, tag, message string)

func DefaultProfile() Profile   { return model.DefaultProfile() }
func DefaultSettings() Settings { return model.DefaultSettings() }
func NormalizeProxy(s string) string {
	return model.NormalizeProxy(s)
}

// BuildXrayConfig membangun config JSON Xray-core lengkap (inbound SOCKS di
// 127.0.0.1:socksPort + outbound sesuai profil).
func BuildXrayConfig(p Profile, s Settings, socksPort int) ([]byte, error) {
	return config.Build(p, s, socksPort)
}

// ExpandPayload mengganti placeholder payload HTTP.
func ExpandPayload(tpl, host string, port int) string {
	return payload.Expand(tpl, host, port)
}

// DialSSH menjalankan rantai TCP -> proxy -> payload -> TLS/SNI -> SSH
// (password-only) dan mengembalikan klien SSH.
func DialSSH(ctx context.Context, p Profile, s Settings, dialer DialFunc) (*xssh.Client, error) {
	return sshdial.DialProfile(ctx, p, s, dialer, nil)
}

// Gateway adalah klien udpgw untuk relay UDP.
type Gateway interface {
	Send(dst netip.AddrPort, data []byte) error
	Receive() (netip.AddrPort, []byte, error)
	Close() error
}

type udpgwAdapter struct {
	c *udpgw.Client
}

func (a udpgwAdapter) Send(dst netip.AddrPort, data []byte) error { return a.c.Send(dst, data) }

func (a udpgwAdapter) Receive() (netip.AddrPort, []byte, error) {
	p, err := a.c.Receive()
	if err != nil {
		return netip.AddrPort{}, nil, err
	}
	return p.Addr, p.Data, nil
}

func (a udpgwAdapter) Close() error { return a.c.Close() }

// StartUDPGW membuka channel SSH direct-tcpip ke host:port lalu menjalankan
// klien udpgw dengan keepalive berkala.
func StartUDPGW(conn *xssh.Client, host string, port int) (Gateway, error) {
	c, err := udpgw.OpenViaSSH(conn, host, port)
	if err != nil {
		return nil, err
	}
	c.StartKeepalive(udpgw.DefaultKeepaliveInterval)
	return udpgwAdapter{c: c}, nil
}

// Engine mengelola satu sesi tunnel aktif.
type Engine struct {
	mu        sync.Mutex
	running   bool
	socks     *socks.Server
	sshClient *xssh.Client
	xrayInst  *core.Instance
	socksAddr string
	logger    LogFunc
}

// New membuat Engine baru.
func New() *Engine {
	return &Engine{}
}

// SocksAddr mengembalikan alamat SOCKS5 lokal setelah Start berhasil.
func (e *Engine) SocksAddr() string {
	e.mu.Lock()
	defer e.mu.Unlock()
	return e.socksAddr
}

func (e *Engine) logf(level, tag, msg string) {
	e.mu.Lock()
	l := e.logger
	e.mu.Unlock()
	if l != nil {
		l(level, tag, msg)
	}
}

// Start membaca JSON profil + pengaturan (camelCase, mirror model Kotlin),
// menjalankan tunnel, dan membuka SOCKS5 lokal di 127.0.0.1:socksPort
// (socksPort 0 = pilih port bebas).
func (e *Engine) Start(profileJSON, settingsJSON string, socksPort int, logger LogFunc) error {
	var p Profile
	if err := json.Unmarshal([]byte(profileJSON), &p); err != nil {
		return fmt.Errorf("profil JSON tidak valid: %w", err)
	}
	s := model.DefaultSettings()
	if strings.TrimSpace(settingsJSON) != "" {
		if err := json.Unmarshal([]byte(settingsJSON), &s); err != nil {
			return fmt.Errorf("settings JSON tidak valid: %w", err)
		}
	}
	return e.StartProfile(p, s, socksPort, logger)
}

// StartProfile menjalankan engine dengan struct profil + settings.
func (e *Engine) StartProfile(p Profile, s Settings, socksPort int, logger LogFunc) error {
	e.mu.Lock()
	if e.running {
		e.mu.Unlock()
		return fmt.Errorf("engine sudah berjalan")
	}
	e.running = true
	e.logger = logger
	e.socksAddr = ""
	e.mu.Unlock()

	p = p.Normalized()
	s = s.Normalized()

	var err error
	if p.IsSSH() {
		err = e.startSSH(p, s, socksPort)
	} else {
		err = e.startXray(p, s, socksPort)
	}
	if err != nil {
		e.cleanup()
		e.mu.Lock()
		e.running = false
		e.logger = nil
		e.mu.Unlock()
		return err
	}
	return nil
}

func (e *Engine) startXray(p Profile, s Settings, socksPort int) error {
	port := socksPort
	if port <= 0 {
		free, err := freePort()
		if err != nil {
			return err
		}
		port = free
	}
	cfgJSON, err := BuildXrayConfig(p, s, port)
	if err != nil {
		return err
	}
	pbCfg, err := serial.LoadJSONConfig(bytes.NewReader(cfgJSON))
	if err != nil {
		return fmt.Errorf("config Xray ditolak xray-core: %w", err)
	}
	inst, err := core.New(pbCfg)
	if err != nil {
		return fmt.Errorf("gagal membuat instance Xray: %w", err)
	}
	if err := inst.Start(); err != nil {
		return fmt.Errorf("gagal memulai Xray: %w", err)
	}
	addr := net.JoinHostPort("127.0.0.1", fmt.Sprintf("%d", port))
	e.mu.Lock()
	e.xrayInst = inst
	e.socksAddr = addr
	e.mu.Unlock()
	e.logf(LevelOK, "xray", fmt.Sprintf("Xray core aktif (SOCKS lokal %s)", addr))
	return nil
}

func (e *Engine) startSSH(p Profile, s Settings, socksPort int) error {
	mode := strings.ToUpper(strings.TrimSpace(p.Mode))
	e.logf(LevelInfo, "ssh", fmt.Sprintf("Menghubungkan SSH ke %s:%d (mode %s)", p.Host, p.Port, mode))

	ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
	defer cancel()
	client, err := sshdial.DialProfile(ctx, p, s, nil, func(format string, args ...any) {
		e.logf(LevelInfo, "ssh", fmt.Sprintf(format, args...))
	})
	if err != nil {
		e.logf(LevelError, "ssh", err.Error())
		return err
	}
	e.mu.Lock()
	e.sshClient = client
	e.mu.Unlock()
	e.logf(LevelOK, "ssh", fmt.Sprintf("SSH terhubung sebagai %s", p.Username))

	cfg := socks.Config{
		Handler: socks.HandlerFunc(func(ctx context.Context, network, addr string) (net.Conn, error) {
			type result struct {
				c   net.Conn
				err error
			}
			ch := make(chan result, 1)
			go func() {
				c, err := client.Dial(network, addr)
				ch <- result{c, err}
			}()
			select {
			case <-ctx.Done():
				return nil, ctx.Err()
			case r := <-ch:
				if r.err != nil {
					return nil, fmt.Errorf("channel SSH ke %s gagal: %w", addr, r.err)
				}
				return r.c, nil
			}
		}),
		Logf: func(format string, args ...any) {
			msg := fmt.Sprintf(format, args...)
			level := LevelInfo
			if strings.Contains(msg, "ditolak") || strings.Contains(msg, "gagal") {
				level = LevelWarn
			}
			e.logf(level, "socks", msg)
		},
	}

	if s.UdpgwEnabled {
		host := s.UdpgwHost
		port := s.UdpgwPort
		e.logf(LevelInfo, "udpgw", fmt.Sprintf("UDPGW aktif via %s:%d", host, port))
		cfg.OpenUDP = func() (socks.UDPGateway, error) {
			gw, err := udpgw.OpenViaSSH(client, host, port)
			if err != nil {
				return nil, err
			}
			gw.StartKeepalive(udpgw.DefaultKeepaliveInterval)
			return udpgwAdapter{c: gw}, nil
		}
	} else {
		e.logf(LevelInfo, "udpgw", "UDPGW nonaktif; UDP akan ditolak")
	}

	listenAddr := "127.0.0.1:0"
	if socksPort > 0 {
		listenAddr = net.JoinHostPort("127.0.0.1", fmt.Sprintf("%d", socksPort))
	}
	srv, err := socks.Listen(listenAddr, cfg)
	if err != nil {
		client.Close()
		return err
	}
	addr := srv.Addr().String()
	e.mu.Lock()
	e.socks = srv
	e.socksAddr = addr
	e.mu.Unlock()
	e.logf(LevelOK, "socks", fmt.Sprintf("SOCKS5 lokal siap di %s", addr))
	return nil
}

// Stop menghentikan tunnel dan menutup listener SOCKS5. Aman dipanggil
// berulang.
func (e *Engine) Stop() error {
	e.cleanup()
	e.mu.Lock()
	wasRunning := e.running
	e.running = false
	e.socksAddr = ""
	e.mu.Unlock()
	if wasRunning {
		e.logf(LevelInfo, "engine", "Engine dihentikan")
	}
	return nil
}

func (e *Engine) cleanup() {
	e.mu.Lock()
	srv := e.socks
	client := e.sshClient
	inst := e.xrayInst
	e.socks = nil
	e.sshClient = nil
	e.xrayInst = nil
	e.mu.Unlock()

	if srv != nil {
		_ = srv.Close()
	}
	if client != nil {
		_ = client.Close()
	}
	if inst != nil {
		_ = inst.Close()
	}
}

func freePort() (int, error) {
	l, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return 0, fmt.Errorf("gagal mencari port SOCKS bebas: %w", err)
	}
	defer l.Close()
	return l.Addr().(*net.TCPAddr).Port, nil
}
