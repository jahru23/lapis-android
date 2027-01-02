package config

import (
	"bytes"
	"encoding/json"
	"testing"

	"github.com/xtls/xray-core/infra/conf/serial"

	"lapis.id/engine/internal/model"
)

func decode(t *testing.T, b []byte) map[string]any {
	t.Helper()
	var m map[string]any
	if err := json.Unmarshal(b, &m); err != nil {
		t.Fatalf("JSON tidak valid: %v\n%s", err, b)
	}
	return m
}

func TestBuildVLESSWSTLSMux(t *testing.T) {
	p := model.Profile{
		ID: "sg-xray", Name: "SG Xray", Type: "XRAY",
		Address: "sg01.lapis.net", Port: 443, Protocol: "VLESS",
		UUID: "8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01", Encryption: "none", Flow: "xtls-rprx-vision",
		Network: "WS", Host: "sg01.lapis.net", Path: "/ws",
		Security: "TLS", SNI: "www.cloudflare.com", Fingerprint: "chrome", ALPN: "h2,http/1.1",
		MuxEnabled: true, MuxMaxInnerConns: 8, MuxXudpMaxInnerConns: 4, MuxXudpProxyUDP443: "reject",
	}
	s := model.DefaultSettings()
	b, err := Build(p, s, 10808)
	if err != nil {
		t.Fatal(err)
	}
	m := decode(t, b)

	in := m["inbounds"].([]any)[0].(map[string]any)
	if in["protocol"] != "socks" || in["listen"] != "127.0.0.1" || in["port"].(float64) != 10808 {
		t.Fatalf("inbound SOCKS salah: %v", in)
	}
	settings := in["settings"].(map[string]any)
	if settings["auth"] != "noauth" || settings["udp"] != false {
		t.Fatalf("settings inbound salah: %v", settings)
	}

	out := m["outbounds"].([]any)[0].(map[string]any)
	if out["protocol"] != "vless" {
		t.Fatalf("protocol outbound = %v", out["protocol"])
	}
	vnext := out["settings"].(map[string]any)["vnext"].([]any)[0].(map[string]any)
	if vnext["address"] != "sg01.lapis.net" || vnext["port"].(float64) != 443 {
		t.Fatalf("vnext salah: %v", vnext)
	}
	user := vnext["users"].([]any)[0].(map[string]any)
	if user["id"] != p.UUID || user["encryption"] != "none" || user["flow"] != "xtls-rprx-vision" {
		t.Fatalf("user VLESS salah: %v", user)
	}

	stream := out["streamSettings"].(map[string]any)
	if stream["network"] != "ws" || stream["security"] != "tls" {
		t.Fatalf("stream salah: %v", stream)
	}
	ws := stream["wsSettings"].(map[string]any)
	if ws["host"] != "sg01.lapis.net" || ws["path"] != "/ws" {
		t.Fatalf("wsSettings salah: %v", ws)
	}
	tls := stream["tlsSettings"].(map[string]any)
	if tls["serverName"] != "www.cloudflare.com" || tls["fingerprint"] != "chrome" {
		t.Fatalf("tlsSettings salah: %v", tls)
	}
	alpn := tls["alpn"].([]any)
	if len(alpn) != 2 || alpn[0] != "h2" || alpn[1] != "http/1.1" {
		t.Fatalf("alpn salah: %v", alpn)
	}
	if _, ok := tls["allowInsecure"]; ok {
		t.Fatalf("allowInsecure tidak boleh muncul saat false")
	}
	mux := out["mux"].(map[string]any)
	if mux["enabled"] != true || mux["concurrency"].(float64) != 8 || mux["xudpConcurrency"].(float64) != 4 || mux["xudpProxyUDP443"] != "reject" {
		t.Fatalf("mux salah: %v", mux)
	}

	// Harus bisa diparse xray-core.
	if _, err := serial.LoadJSONConfig(bytes.NewReader(b)); err != nil {
		t.Fatalf("xray-core menolak config: %v\n%s", err, b)
	}
}

func TestBuildVMessSecurityAndNetworks(t *testing.T) {
	base := model.Profile{
		Type: "XRAY", Address: "vm.example.com", Port: 8443, Protocol: "VMESS",
		UUID: "11111111-2222-3333-4444-555555555555", VMessSecurity: "aes-128-gcm",
		Network: "GRPC", ServiceName: "svc", GrpcMode: "multi", Authority: "auth.example.com",
		Security: "TLS", SNI: "vm.example.com", Fingerprint: "firefox",
	}
	// allowInsecure sudah dihapus dari xray-core v1.260327: Build harus menolak
	// dengan pesan jelas, bukan menghasilkan config yang gagal di-parse.
	badInsecure := base
	badInsecure.AllowInsecure = true
	if _, err := Build(badInsecure, model.DefaultSettings(), 1080); err == nil {
		t.Fatalf("allowInsecure=true harus ditolak dengan pesan jelas")
	}
	b, err := Build(base, model.DefaultSettings(), 1080)
	if err != nil {
		t.Fatal(err)
	}
	m := decode(t, b)
	out := m["outbounds"].([]any)[0].(map[string]any)
	if out["protocol"] != "vmess" {
		t.Fatalf("protocol = %v", out["protocol"])
	}
	user := out["settings"].(map[string]any)["vnext"].([]any)[0].(map[string]any)["users"].([]any)[0].(map[string]any)
	if user["security"] != "aes-128-gcm" || user["id"] != base.UUID {
		t.Fatalf("user VMess salah: %v", user)
	}
	stream := out["streamSettings"].(map[string]any)
	if stream["network"] != "grpc" {
		t.Fatalf("network = %v", stream["network"])
	}
	grpc := stream["grpcSettings"].(map[string]any)
	if grpc["serviceName"] != "svc" || grpc["multiMode"] != true || grpc["authority"] != "auth.example.com" {
		t.Fatalf("grpcSettings salah: %v", grpc)
	}
	tls := stream["tlsSettings"].(map[string]any)
	if _, has := tls["allowInsecure"]; has {
		t.Fatalf("allowInsecure tidak boleh muncul di JSON: %v", tls)
	}
	if _, err := serial.LoadJSONConfig(bytes.NewReader(b)); err != nil {
		t.Fatalf("xray-core menolak VMess gRPC/TLS: %v", err)
	}

	// Variasi transport: TCP+http, HTTPUpgrade, XHTTP.
	for _, tc := range []struct {
		network string
		host    string
		path    string
		header  string
	}{
		{"TCP", "tcp.example.com", "/raw", "http"},
		{"HTTPUPGRADE", "hu.example.com", "/up", ""},
		{"XHTTP", "xh.example.com", "/x", ""},
		{"TCP", "", "", "none"},
	} {
		p := model.Profile{
			Type: "XRAY", Address: "n.example.com", Port: 443, Protocol: "VLESS",
			UUID: "11111111-2222-3333-4444-555555555555", Network: tc.network,
			Host: tc.host, Path: tc.path, HeaderType: tc.header,
			Security: "TLS", SNI: "n.example.com",
		}
		cfg, err := Build(p, model.DefaultSettings(), 1080)
		if err != nil {
			t.Fatalf("%s: %v", tc.network, err)
		}
		if _, err := serial.LoadJSONConfig(bytes.NewReader(cfg)); err != nil {
			t.Fatalf("xray-core menolak %s: %v\n%s", tc.network, err, cfg)
		}
	}
}

func TestBuildTrojanAndReality(t *testing.T) {
	p := model.Profile{
		Type: "XRAY", Address: "tr.example.com", Port: 443, Protocol: "TROJAN",
		Password: "pass@with:special", Network: "TCP", Security: "TLS", SNI: "tr.example.com",
		MuxEnabled: true,
	}
	b, err := Build(p, model.DefaultSettings(), 1080)
	if err != nil {
		t.Fatal(err)
	}
	m := decode(t, b)
	out := m["outbounds"].([]any)[0].(map[string]any)
	if out["protocol"] != "trojan" {
		t.Fatalf("protocol = %v", out["protocol"])
	}
	srv := out["settings"].(map[string]any)["servers"].([]any)[0].(map[string]any)
	if srv["password"] != "pass@with:special" || srv["address"] != "tr.example.com" {
		t.Fatalf("server Trojan salah: %v", srv)
	}
	if _, hasMux := out["mux"]; hasMux {
		t.Fatalf("Trojan tidak boleh punya mux")
	}
	if _, err := serial.LoadJSONConfig(bytes.NewReader(b)); err != nil {
		t.Fatalf("xray-core menolak Trojan: %v", err)
	}

	r := model.Profile{
		Type: "XRAY", Address: "r.example.com", Port: 443, Protocol: "VLESS",
		UUID: "11111111-2222-3333-4444-555555555555", Network: "TCP", Security: "REALITY",
		SNI: "www.microsoft.com", Fingerprint: "chrome",
		PublicKey: "jNXHt1yRo0vDuchQlIP6Z0ZvjT3KtzVI-T4E7RoLJS0", ShortID: "0123abcd", SpiderX: "/x",
	}
	b, err = Build(r, model.DefaultSettings(), 1080)
	if err != nil {
		t.Fatal(err)
	}
	m = decode(t, b)
	out = m["outbounds"].([]any)[0].(map[string]any)
	stream := out["streamSettings"].(map[string]any)
	if stream["security"] != "reality" {
		t.Fatalf("security = %v", stream["security"])
	}
	rs := stream["realitySettings"].(map[string]any)
	if rs["serverName"] != "www.microsoft.com" || rs["publicKey"] != r.PublicKey || rs["shortId"] != "0123abcd" || rs["spiderX"] != "/x" || rs["fingerprint"] != "chrome" {
		t.Fatalf("realitySettings salah: %v", rs)
	}
	if _, hasTLS := stream["tlsSettings"]; hasTLS {
		t.Fatalf("Reality tidak boleh punya tlsSettings")
	}
	if _, err := serial.LoadJSONConfig(bytes.NewReader(b)); err != nil {
		t.Fatalf("xray-core menolak Reality: %v", err)
	}
}

func TestBuildValidation(t *testing.T) {
	s := model.DefaultSettings()
	cases := []model.Profile{
		{Type: "XRAY", Address: "", Port: 443, Protocol: "VLESS", UUID: "x"},
		{Type: "XRAY", Address: "a", Port: 0, Protocol: "VLESS", UUID: "x"},
		{Type: "XRAY", Address: "a", Port: 443, Protocol: "VLESS", UUID: ""},
		{Type: "XRAY", Address: "a", Port: 443, Protocol: "VMESS", UUID: ""},
		{Type: "XRAY", Address: "a", Port: 443, Protocol: "TROJAN", Password: ""},
		{Type: "XRAY", Address: "a", Port: 443, Protocol: "SSH", UUID: "x"},
		{Type: "XRAY", Address: "a", Port: 443, Protocol: "VLESS", UUID: "x", Network: "WS", Security: "REALITY", SNI: "s", PublicKey: "k"},
		{Type: "XRAY", Address: "a", Port: 443, Protocol: "VLESS", UUID: "x", Network: "TCP", Security: "REALITY", SNI: "s", PublicKey: ""},
		{Type: "XRAY", Address: "a", Port: 443, Protocol: "VLESS", UUID: "x", Network: "TCP", Security: "REALITY", SNI: "", PublicKey: "k"},
	}
	for i, p := range cases {
		if _, err := Build(p, s, 1080); err == nil {
			t.Errorf("kasus %d seharusnya error: %+v", i, p)
		}
	}
	p := model.Profile{Type: "XRAY", Address: "a", Port: 443, Protocol: "VLESS", UUID: "x"}
	if _, err := Build(p, s, 0); err == nil {
		t.Errorf("socksPort 0 harus error")
	}
	if _, err := Build(p, s, 70000); err == nil {
		t.Errorf("socksPort > 65535 harus error")
	}
}

func TestBuildH2RejectedAndNoneSecurity(t *testing.T) {
	h2 := model.Profile{
		Type: "XRAY", Address: "h2.example.com", Port: 443, Protocol: "VLESS",
		UUID: "x", Network: "H2", Security: "NONE", Host: "h2.example.com", Path: "/h2",
	}
	if _, err := Build(h2, model.DefaultSettings(), 1080); err == nil {
		t.Fatalf("network H2 harus ditolak dengan pesan jelas (dihapus xray-core)")
	}
	// Security NONE tetap valid untuk transport yang didukung (WS).
	p := model.Profile{
		Type: "XRAY", Address: "ws.example.com", Port: 443, Protocol: "VLESS",
		UUID: "x", Network: "WS", Security: "NONE", Host: "ws.example.com", Path: "/ws",
	}
	b, err := Build(p, model.DefaultSettings(), 1080)
	if err != nil {
		t.Fatal(err)
	}
	m := decode(t, b)
	stream := m["outbounds"].([]any)[0].(map[string]any)["streamSettings"].(map[string]any)
	if stream["network"] != "ws" || stream["security"] != "none" {
		t.Fatalf("stream WS/none salah: %v", stream)
	}
	if _, hasTLS := stream["tlsSettings"]; hasTLS {
		t.Fatalf("security none tidak boleh punya tlsSettings")
	}
	if _, err := serial.LoadJSONConfig(bytes.NewReader(b)); err != nil {
		t.Fatalf("xray-core menolak WS/none: %v", err)
	}
}
