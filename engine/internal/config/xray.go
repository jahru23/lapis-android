// Package config membangun config JSON Xray-core dari Profile + Settings.
package config

import (
	"encoding/json"
	"fmt"
	"strings"

	"lapis.id/engine/internal/model"
)

type logConfig struct {
	LogLevel string `json:"loglevel"`
}

type socksInboundSettings struct {
	Auth string `json:"auth"`
	UDP  bool   `json:"udp"`
}

type inbound struct {
	Tag      string               `json:"tag"`
	Listen   string               `json:"listen"`
	Port     int                  `json:"port"`
	Protocol string               `json:"protocol"`
	Settings socksInboundSettings `json:"settings"`
}

type muxConfig struct {
	Enabled         bool   `json:"enabled"`
	Concurrency     int    `json:"concurrency"`
	XudpConcurrency int    `json:"xudpConcurrency"`
	XudpProxyUDP443 string `json:"xudpProxyUDP443"`
}

type outbound struct {
	Tag            string         `json:"tag"`
	Protocol       string         `json:"protocol"`
	Settings       map[string]any `json:"settings"`
	StreamSettings map[string]any `json:"streamSettings,omitempty"`
	Mux            *muxConfig     `json:"mux,omitempty"`
}

type xrayConfig struct {
	Log       logConfig  `json:"log"`
	Inbounds  []inbound  `json:"inbounds"`
	Outbounds []outbound `json:"outbounds"`
}

func enumUpper(v, def string) string {
	v = strings.ToUpper(strings.TrimSpace(v))
	if v == "" {
		return def
	}
	return v
}

// Build membangun config JSON Xray: inbound SOCKS5 lokal di 127.0.0.1:socksPort
// dan satu outbound sesuai profil.
func Build(p model.Profile, s model.Settings, socksPort int) ([]byte, error) {
	p = p.Normalized()
	if socksPort <= 0 || socksPort > 65535 {
		return nil, fmt.Errorf("port SOCKS lokal tidak valid: %d", socksPort)
	}
	addr := strings.TrimSpace(p.Address)
	if addr == "" {
		return nil, fmt.Errorf("alamat server Xray kosong")
	}
	if p.Port <= 0 || p.Port > 65535 {
		return nil, fmt.Errorf("port server Xray tidak valid: %d", p.Port)
	}
	if p.AllowInsecure {
		// xray-core v1.260327 menghapus allowInsecure (diganti pinnedPeerCertSha256 /
		// verifyPeerCertByName); config dengan allowInsecure pasti ditolak saat parse.
		return nil, fmt.Errorf("allowInsecure tidak didukung xray-core v1.260327 — gunakan sertifikat valid atau pinnedPeerCertSha256")
	}

	protocol := enumUpper(p.Protocol, "VLESS")
	out := outbound{
		Tag:      "proxy",
		Protocol: strings.ToLower(protocol),
	}

	switch protocol {
	case "VLESS":
		uuid := strings.TrimSpace(p.UUID)
		if uuid == "" {
			return nil, fmt.Errorf("UUID VLESS kosong")
		}
		enc := strings.TrimSpace(p.Encryption)
		if enc == "" {
			enc = "none"
		}
		flow := strings.TrimSpace(p.Flow)
		if strings.EqualFold(flow, "none") {
			flow = ""
		}
		user := map[string]any{
			"id":         uuid,
			"encryption": enc,
		}
		if flow != "" {
			user["flow"] = flow
		}
		out.Settings = map[string]any{
			"vnext": []any{
				map[string]any{
					"address": addr,
					"port":    p.Port,
					"users":   []any{user},
				},
			},
		}
	case "VMESS":
		uuid := strings.TrimSpace(p.UUID)
		if uuid == "" {
			return nil, fmt.Errorf("UUID VMess kosong")
		}
		sec := strings.TrimSpace(p.VMessSecurity)
		if sec == "" {
			sec = "auto"
		}
		out.Settings = map[string]any{
			"vnext": []any{
				map[string]any{
					"address": addr,
					"port":    p.Port,
					"users": []any{
						map[string]any{
							"id":       uuid,
							"security": sec,
							"alterId":  0,
						},
					},
				},
			},
		}
	case "TROJAN":
		if p.Password == "" {
			return nil, fmt.Errorf("password Trojan kosong")
		}
		out.Settings = map[string]any{
			"servers": []any{
				map[string]any{
					"address":  addr,
					"port":     p.Port,
					"password": p.Password,
				},
			},
		}
	default:
		return nil, fmt.Errorf("protokol Xray tidak didukung: %q", p.Protocol)
	}

	stream, err := buildStream(p, addr)
	if err != nil {
		return nil, err
	}
	out.StreamSettings = stream

	if p.MuxEnabled && protocol != "TROJAN" {
		udp443 := strings.ToLower(strings.TrimSpace(p.MuxXudpProxyUDP443))
		if udp443 == "" {
			udp443 = "reject"
		}
		switch udp443 {
		case "reject", "allow", "skip":
		default:
			return nil, fmt.Errorf("xudpProxyUdp443 tidak valid: %q", p.MuxXudpProxyUDP443)
		}
		out.Mux = &muxConfig{
			Enabled:         true,
			Concurrency:     p.MuxMaxInnerConns,
			XudpConcurrency: p.MuxXudpMaxInnerConns,
			XudpProxyUDP443: udp443,
		}
	}

	cfg := xrayConfig{
		Log: logConfig{LogLevel: "warning"},
		Inbounds: []inbound{
			{
				Tag:      "socks-in",
				Listen:   "127.0.0.1",
				Port:     socksPort,
				Protocol: "socks",
				Settings: socksInboundSettings{Auth: "noauth", UDP: false},
			},
		},
		Outbounds: []outbound{out},
	}
	return json.MarshalIndent(cfg, "", "  ")
}

func buildStream(p model.Profile, addr string) (map[string]any, error) {
	network := enumUpper(p.Network, "WS")
	security := enumUpper(p.Security, "TLS")
	if security == "" {
		security = "NONE"
	}

	stream := map[string]any{}

	switch network {
	case "TCP":
		stream["network"] = "tcp"
		headerType := strings.ToLower(strings.TrimSpace(p.HeaderType))
		if headerType == "" {
			headerType = "none"
		}
		switch headerType {
		case "none":
			stream["tcpSettings"] = map[string]any{
				"header": map[string]any{"type": "none"},
			}
		case "http":
			path := strings.TrimSpace(p.Path)
			if path == "" {
				path = "/"
			}
			req := map[string]any{
				"path": []string{path},
			}
			if h := strings.TrimSpace(p.Host); h != "" {
				req["headers"] = map[string]any{"Host": []string{h}}
			}
			stream["tcpSettings"] = map[string]any{
				"header": map[string]any{
					"type":    "http",
					"request": req,
				},
			}
		default:
			return nil, fmt.Errorf("headerType TCP tidak didukung: %q", p.HeaderType)
		}
	case "WS":
		stream["network"] = "ws"
		ws := map[string]any{}
		if h := strings.TrimSpace(p.Host); h != "" {
			ws["host"] = h
		}
		path := strings.TrimSpace(p.Path)
		if path == "" {
			path = "/"
		}
		ws["path"] = path
		stream["wsSettings"] = ws
	case "GRPC":
		stream["network"] = "grpc"
		grpc := map[string]any{}
		if sn := strings.TrimSpace(p.ServiceName); sn != "" {
			grpc["serviceName"] = sn
		}
		if strings.EqualFold(strings.TrimSpace(p.GrpcMode), "multi") {
			grpc["multiMode"] = true
		} else {
			grpc["multiMode"] = false
		}
		if a := strings.TrimSpace(p.Authority); a != "" {
			grpc["authority"] = a
		}
		stream["grpcSettings"] = grpc
	case "HTTPUPGRADE":
		stream["network"] = "httpupgrade"
		hu := map[string]any{}
		if h := strings.TrimSpace(p.Host); h != "" {
			hu["host"] = h
		}
		path := strings.TrimSpace(p.Path)
		if path == "" {
			path = "/"
		}
		hu["path"] = path
		stream["httpupgradeSettings"] = hu
	case "XHTTP":
		stream["network"] = "xhttp"
		xh := map[string]any{}
		if h := strings.TrimSpace(p.Host); h != "" {
			xh["host"] = h
		}
		path := strings.TrimSpace(p.Path)
		if path == "" {
			path = "/"
		}
		xh["path"] = path
		if m := strings.TrimSpace(p.XhttpMode); m != "" {
			xh["mode"] = m
		}
		stream["xhttpSettings"] = xh
	case "H2":
		// Xray-core v1.260327 menghapus transport HTTP/2 murni — tolak lebih awal
		// dengan pesan yang bisa ditindaklanjuti, bukan error parse config.
		return nil, fmt.Errorf("network H2 tidak didukung xray-core v1.260327 — gunakan XHTTP atau WebSocket")
	default:
		return nil, fmt.Errorf("network Xray tidak didukung: %q", p.Network)
	}

	sni := strings.TrimSpace(p.SNI)
	if sni == "" {
		sni = addr
	}
	fingerprint := strings.TrimSpace(p.Fingerprint)

	switch security {
	case "NONE", "":
		stream["security"] = "none"
	case "TLS":
		stream["security"] = "tls"
		tlsSettings := map[string]any{
			"serverName": sni,
		}
		if fingerprint != "" && !strings.EqualFold(fingerprint, "none") {
			tlsSettings["fingerprint"] = fingerprint
		}
		if alpn := parseALPN(p.ALPN); len(alpn) > 0 {
			tlsSettings["alpn"] = alpn
		}
		stream["tlsSettings"] = tlsSettings
	case "REALITY":
		if network != "TCP" && network != "XHTTP" && network != "GRPC" {
			return nil, fmt.Errorf("Reality hanya mendukung TCP, XHTTP, atau gRPC (dipilih %s)", p.Network)
		}
		pub := strings.TrimSpace(p.PublicKey)
		if pub == "" {
			return nil, fmt.Errorf("public key Reality kosong")
		}
		if strings.TrimSpace(p.SNI) == "" {
			return nil, fmt.Errorf("SNI Reality kosong")
		}
		stream["security"] = "reality"
		rs := map[string]any{
			"serverName": strings.TrimSpace(p.SNI),
			"publicKey":  pub,
			"shortId":    strings.TrimSpace(p.ShortID),
			"spiderX":    strings.TrimSpace(p.SpiderX),
		}
		if fingerprint != "" && !strings.EqualFold(fingerprint, "none") {
			rs["fingerprint"] = fingerprint
		}
		if v := strings.TrimSpace(p.Mldsa65Verify); v != "" {
			rs["mldsa65Verify"] = v
		}
		stream["realitySettings"] = rs
	default:
		return nil, fmt.Errorf("security Xray tidak didukung: %q", p.Security)
	}
	return stream, nil
}

func parseALPN(v string) []string {
	var out []string
	for _, part := range strings.Split(v, ",") {
		part = strings.TrimSpace(part)
		if part == "" || strings.EqualFold(part, "none") {
			continue
		}
		out = append(out, part)
	}
	return out
}
