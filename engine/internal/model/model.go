// Package model berisi tipe data JSON yang mencerminkan model Kotlin
// (XrayProfile, SshProfile, AppSettings) dengan tag camelCase yang sama.
package model

import (
	"encoding/json"
	"fmt"
	"net"
	"strconv"
	"strings"
)

// DefaultPayload sama dengan ProfileRules.DEFAULT_PAYLOAD di Kotlin.
const DefaultPayload = "CONNECT [host_port] HTTP/1.1[crlf]\nHost: [host][crlf]\nUser-Agent: [ua][crlf]\nConnection: Keep-Alive[crlf][crlf]"

const DefaultProxyPort = 8080

// Profile menggabungkan field XrayProfile dan SshProfile.
type Profile struct {
	ID   string `json:"id"`
	Name string `json:"name"`
	Type string `json:"type"` // "XRAY" | "SSH"

	// Xray
	Address       string `json:"address"`
	Port          int    `json:"port"`
	Protocol      string `json:"protocol"` // VLESS | VMESS | TROJAN
	UUID          string `json:"uuid"`
	Password      string `json:"password"`
	Encryption    string `json:"encryption"`
	VMessSecurity string `json:"vmessSecurity"`
	Flow          string `json:"flow"`
	Network       string `json:"network"` // TCP | WS | GRPC | HTTPUPGRADE | XHTTP | H2
	Host          string `json:"host"`
	Path          string `json:"path"`
	HeaderType    string `json:"headerType"`
	GrpcMode      string `json:"grpcMode"`
	ServiceName   string `json:"serviceName"`
	Authority     string `json:"authority"`
	XhttpMode     string `json:"xhttpMode"`
	Security      string `json:"security"` // NONE | TLS | REALITY
	SNI           string `json:"sni"`
	Fingerprint   string `json:"fingerprint"`
	ALPN          string `json:"alpn"`
	AllowInsecure bool   `json:"allowInsecure"`
	PublicKey     string `json:"publicKey"`
	ShortID       string `json:"shortId"`
	SpiderX       string `json:"spiderX"`
	Mldsa65Verify string `json:"mldsa65Verify"`

	MuxEnabled           bool   `json:"muxEnabled"`
	MuxMaxInnerConns     int    `json:"muxMaxInnerConns"`
	MuxMaxReuseTimes     *int   `json:"muxMaxReuseTimes"`
	MuxXudpMaxInnerConns int    `json:"muxXudpMaxInnerConns"`
	MuxXudpMaxReuseTimes *int   `json:"muxXudpMaxReuseTimes"`
	MuxXudpProxyUDP443   string `json:"muxXudpProxyUdp443"`

	// SSH
	Username          string `json:"username"`
	Mode              string `json:"mode"` // DIRECT | PAYLOAD | SNI | PROXY
	Payload           string `json:"payload"`
	VerifyCertificate bool   `json:"verifyCertificate"`
	ProxyType         string `json:"proxyType"` // http | socks5 (juga menerima HTTP/SOCKS5)
	Proxy             string `json:"proxy"`

	LatencyMs *int `json:"latencyMs"`
}

// Settings mencerminkan AppSettings Kotlin.
type Settings struct {
	ProxyType          string `json:"proxyType"`
	ProxyDefault       string `json:"proxyDefault"`
	CompressionEnabled bool   `json:"compressionEnabled"`
	SshBits            int    `json:"sshBits"`
	AutoReconnect      bool   `json:"autoReconnect"`
	AutoConnect        bool   `json:"autoConnect"`
	KillSwitch         bool   `json:"killSwitch"`
	UdpgwEnabled       bool   `json:"udpgwEnabled"`
	UdpgwHost          string `json:"udpgwHost"`
	UdpgwPort          int    `json:"udpgwPort"`
	// KnownHostsFile: path file known_hosts (TOFU) untuk verifikasi host key SSH.
	// Kosong = penyimpanan in-memory per proses (tetap TOFU, tidak persisten).
	KnownHostsFile string `json:"knownHostsFile"`
}

// DefaultProfile mengisi nilai default yang sama dengan data class Kotlin.
func DefaultProfile() Profile {
	return Profile{
		Type:                 "XRAY",
		Port:                 443,
		Protocol:             "VLESS",
		Encryption:           "none",
		VMessSecurity:        "auto",
		Network:              "WS",
		HeaderType:           "none",
		GrpcMode:             "gun",
		XhttpMode:            "auto",
		Security:             "TLS",
		Fingerprint:          "chrome",
		MuxMaxInnerConns:     8,
		MuxXudpMaxInnerConns: 8,
		MuxXudpProxyUDP443:   "reject",
		Mode:                 "DIRECT",
		Payload:              DefaultPayload,
		ProxyType:            "http",
	}
}

// DefaultSettings mengisi nilai default AppSettings Kotlin.
func DefaultSettings() Settings {
	return Settings{
		ProxyType:          "http",
		ProxyDefault:       "127.0.0.1:8080",
		CompressionEnabled: true,
		AutoReconnect:      true,
		AutoConnect:        true,
		KillSwitch:         true,
		UdpgwEnabled:       false,
		UdpgwHost:          "127.0.0.1",
		UdpgwPort:          7300,
	}
}

func (p *Profile) UnmarshalJSON(data []byte) error {
	*p = DefaultProfile()
	var keys map[string]json.RawMessage
	if err := json.Unmarshal(data, &keys); err != nil {
		return err
	}
	type plain Profile
	if err := json.Unmarshal(data, (*plain)(p)); err != nil {
		return err
	}
	if _, ok := keys["type"]; !ok {
		_, hasUser := keys["username"]
		_, hasMode := keys["mode"]
		_, hasAddress := keys["address"]
		if hasUser || hasMode || !hasAddress {
			p.Type = "SSH"
		} else {
			p.Type = "XRAY"
		}
	}
	if _, ok := keys["port"]; !ok && p.IsSSH() {
		p.Port = 443
	}
	return nil
}

func (s *Settings) UnmarshalJSON(data []byte) error {
	*s = DefaultSettings()
	type plain Settings
	if err := json.Unmarshal(data, (*plain)(s)); err != nil {
		return err
	}
	return nil
}

// IsSSH menentukan jenis profil. Field "type" dipakai bila ada; jika kosong,
// ditebak dari field khas SSH.
func (p Profile) IsSSH() bool {
	switch strings.ToUpper(strings.TrimSpace(p.Type)) {
	case "SSH":
		return true
	case "XRAY":
		return false
	}
	return p.Username != "" || p.Mode != "" || p.Address == ""
}

// Normalized menerapkan default untuk field string/int yang kosong pada
// struct yang dibuat langsung di Go (bukan lewat JSON).
func (p Profile) Normalized() Profile {
	d := DefaultProfile()
	if strings.TrimSpace(p.Type) == "" {
		if p.Username != "" || p.Address == "" {
			p.Type = "SSH"
		} else {
			p.Type = "XRAY"
		}
	}
	if p.Protocol == "" {
		p.Protocol = d.Protocol
	}
	if p.Encryption == "" {
		p.Encryption = d.Encryption
	}
	if p.VMessSecurity == "" {
		p.VMessSecurity = d.VMessSecurity
	}
	if p.Network == "" {
		p.Network = d.Network
	}
	if p.HeaderType == "" {
		p.HeaderType = d.HeaderType
	}
	if p.GrpcMode == "" {
		p.GrpcMode = d.GrpcMode
	}
	if p.XhttpMode == "" {
		p.XhttpMode = d.XhttpMode
	}
	if p.Security == "" {
		p.Security = d.Security
	}
	if p.Fingerprint == "" {
		p.Fingerprint = d.Fingerprint
	}
	if p.MuxMaxInnerConns <= 0 {
		p.MuxMaxInnerConns = d.MuxMaxInnerConns
	}
	if p.MuxXudpMaxInnerConns <= 0 {
		p.MuxXudpMaxInnerConns = d.MuxXudpMaxInnerConns
	}
	if p.MuxXudpProxyUDP443 == "" {
		p.MuxXudpProxyUDP443 = d.MuxXudpProxyUDP443
	}
	if p.Port == 0 && p.IsSSH() {
		p.Port = 443
	}
	if p.Mode == "" {
		p.Mode = d.Mode
	}
	if p.Payload == "" && (strings.EqualFold(p.Mode, "PAYLOAD") || strings.EqualFold(p.Mode, "PROXY")) {
		p.Payload = d.Payload
	}
	if p.ProxyType == "" {
		p.ProxyType = d.ProxyType
	}
	return p
}

func (s Settings) Normalized() Settings {
	d := DefaultSettings()
	if s.ProxyType == "" {
		s.ProxyType = d.ProxyType
	}
	if s.ProxyDefault == "" {
		s.ProxyDefault = d.ProxyDefault
	}
	if s.UdpgwHost == "" {
		s.UdpgwHost = d.UdpgwHost
	}
	if s.UdpgwPort <= 0 {
		s.UdpgwPort = d.UdpgwPort
	}
	return s
}

// NormalizeProxy meniru ProfileRules.normalizeProxy: "bug:port" atau "bug"
// (ditambah :8080). Input kosong tetap kosong.
func NormalizeProxy(input string) string {
	s := strings.TrimSpace(input)
	if s == "" {
		return ""
	}
	idx := strings.LastIndex(s, ":")
	if idx > 0 && idx == strings.Index(s, ":") && idx < len(s)-1 && allDigits(s[idx+1:]) {
		return s
	}
	return s + ":" + strconv.Itoa(DefaultProxyPort)
}

func allDigits(s string) bool {
	for _, r := range s {
		if r < '0' || r > '9' {
			return false
		}
	}
	return len(s) > 0
}

// EffectiveProxy meniru ProfileRules.effectiveProxyHostPort.
func EffectiveProxy(p Profile, s Settings) string {
	own := NormalizeProxy(p.Proxy)
	if own != "" {
		return own
	}
	return NormalizeProxy(s.ProxyDefault)
}

// SplitHostPort memisahkan host:port dengan default port bila tidak ada.
func SplitHostPort(addr string, defaultPort int) (string, int, error) {
	addr = strings.TrimSpace(addr)
	if addr == "" {
		return "", 0, fmt.Errorf("alamat kosong")
	}
	if h, p, err := net.SplitHostPort(addr); err == nil {
		port, err := strconv.Atoi(p)
		if err != nil || port <= 0 || port > 65535 {
			return "", 0, fmt.Errorf("port tidak valid: %q", p)
		}
		return h, port, nil
	}
	if strings.Contains(addr, ":") && !strings.HasPrefix(addr, "[") && strings.Count(addr, ":") > 1 {
		// IPv6 tanpa port
		return addr, defaultPort, nil
	}
	return addr, defaultPort, nil
}
