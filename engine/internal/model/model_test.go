package model

import (
	"encoding/json"
	"testing"
)

func TestProfileJSONDefaultsAndSSHDetection(t *testing.T) {
	// XrayProfile tanpa field default (mis. encodeDefaults=false di Kotlin).
	xrayJSON := `{"id":"sg-xray","name":"SG Xray","address":"sg01.lapis.net","port":443,"protocol":"VLESS","uuid":"8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01","network":"WS","security":"TLS","sni":"www.cloudflare.com","host":"sg01.lapis.net","path":"/ws"}`
	var p Profile
	if err := json.Unmarshal([]byte(xrayJSON), &p); err != nil {
		t.Fatal(err)
	}
	if p.IsSSH() {
		t.Fatalf("profil Xray terdeteksi sebagai SSH")
	}
	if p.Encryption != "none" || p.Fingerprint != "chrome" || p.MuxMaxInnerConns != 8 || p.MuxXudpMaxInnerConns != 8 || p.MuxXudpProxyUDP443 != "reject" {
		t.Fatalf("default Xray tidak terisi: %+v", p)
	}
	if p.Mode != "DIRECT" || p.ProxyType != "http" || p.Payload != DefaultPayload {
		t.Fatalf("default SSH tidak terisi: %+v", p)
	}

	// SshProfile tanpa field "type".
	sshJSON := `{"id":"sg-inject","name":"SG Inject","host":"sg01.lapis.net","username":"lapis-sg","password":"rahasia123","mode":"PROXY","payload":"CONNECT [host_port] HTTP/1.1[crlf][crlf]","sni":"","verifyCertificate":false,"proxyType":"HTTP","proxy":"m.facebook.com:8080","latencyMs":24}`
	var sp Profile
	if err := json.Unmarshal([]byte(sshJSON), &sp); err != nil {
		t.Fatal(err)
	}
	if !sp.IsSSH() {
		t.Fatalf("profil SSH tidak terdeteksi sebagai SSH: %+v", sp)
	}
	if sp.Port != 443 {
		t.Fatalf("port default SSH harus 443, dapat %d", sp.Port)
	}
	if sp.VerifyCertificate {
		t.Fatalf("verifyCertificate default harus false")
	}
	if sp.LatencyMs == nil || *sp.LatencyMs != 24 {
		t.Fatalf("latencyMs tidak terbaca")
	}
}

func TestSettingsJSONDefaults(t *testing.T) {
	var s Settings
	if err := json.Unmarshal([]byte(`{"proxyType":"socks5","udpgwEnabled":true}`), &s); err != nil {
		t.Fatal(err)
	}
	if s.ProxyType != "socks5" || !s.UdpgwEnabled {
		t.Fatalf("field eksplisit hilang: %+v", s)
	}
	if !s.KillSwitch || !s.AutoReconnect || !s.CompressionEnabled || s.ProxyDefault != "127.0.0.1:8080" || s.UdpgwHost != "127.0.0.1" || s.UdpgwPort != 7300 {
		t.Fatalf("default settings tidak sesuai AppSettings Kotlin: %+v", s)
	}
}

func TestNormalizeProxy(t *testing.T) {
	cases := map[string]string{
		" m.facebook.com ": "m.facebook.com:8080",
		"bug:1234":         "bug:1234",
		"":                 "",
		"   ":              "",
		"example.com:":     "example.com::8080",
	}
	for in, want := range cases {
		if got := NormalizeProxy(in); got != want {
			t.Errorf("NormalizeProxy(%q) = %q, mau %q", in, got, want)
		}
	}
}

func TestEffectiveProxy(t *testing.T) {
	p := Profile{Type: "SSH", Proxy: "  "}
	s := Settings{ProxyDefault: "127.0.0.1:1080"}
	if got := EffectiveProxy(p, s); got != "127.0.0.1:1080" {
		t.Fatalf("EffectiveProxy = %q", got)
	}
	p.Proxy = "m.facebook.com"
	if got := EffectiveProxy(p, s); got != "m.facebook.com:8080" {
		t.Fatalf("EffectiveProxy = %q", got)
	}
}
