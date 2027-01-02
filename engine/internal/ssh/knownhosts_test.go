package sshdial

import (
	"context"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

func TestHostKeyCallbackTOFUAndMismatch(t *testing.T) {
	path := filepath.Join(t.TempDir(), "known_hosts")
	key1 := newHostKey(t).PublicKey()
	key2 := newHostKey(t).PublicKey()

	cb, err := hostKeyCallback("host.test:22", path, func(string, ...any) {})
	if err != nil {
		t.Fatal(err)
	}
	if err := cb("host.test:22", nil, key1); err != nil {
		t.Fatalf("host baru harus diterima (TOFU): %v", err)
	}
	if err := cb("host.test:22", nil, key1); err != nil {
		t.Fatalf("host key sama harus diterima: %v", err)
	}
	err = cb("host.test:22", nil, key2)
	if err == nil {
		t.Fatalf("host key berubah harus ditolak")
	}
	if !strings.Contains(err.Error(), "berubah") {
		t.Fatalf("pesan error harus menyebut perubahan host key: %v", err)
	}
	raw, rerr := os.ReadFile(path)
	if rerr != nil {
		t.Fatal(rerr)
	}
	lines := strings.Split(strings.TrimSpace(string(raw)), "\n")
	if len(lines) != 1 || !strings.HasPrefix(lines[0], "host.test:22 SHA256:") {
		t.Fatalf("isi known_hosts tidak sesuai: %q", string(raw))
	}
}

func TestHostKeyCallbackInMemoryWhenPathEmpty(t *testing.T) {
	key1 := newHostKey(t).PublicKey()
	key2 := newHostKey(t).PublicKey()
	const host = "memory-only.test:2222"
	cb, err := hostKeyCallback(host, "", func(string, ...any) {})
	if err != nil {
		t.Fatal(err)
	}
	if err := cb(host, nil, key1); err != nil {
		t.Fatalf("TOFU in-memory gagal: %v", err)
	}
	if err := cb(host, nil, key2); err == nil {
		t.Fatalf("host key berubah harus ditolak (in-memory)")
	}
}

func TestDialStoresAndReusesHostKey(t *testing.T) {
	path := filepath.Join(t.TempDir(), "known_hosts")
	cfg := newSSHConfig(t, "u", "p")
	host, port, closeFn := startSSHListener(t, cfg)
	defer closeFn()
	opts := Options{
		Host: host, Port: port, Username: "u", Password: "p",
		Mode: "DIRECT", KnownHostsFile: path, Timeout: 5 * time.Second,
	}
	for i := 0; i < 2; i++ {
		client, err := Dial(context.Background(), opts, nil)
		if err != nil {
			t.Fatalf("dial ke-%d gagal: %v", i+1, err)
		}
		client.Close()
	}
	raw, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(string(raw), "SHA256:") {
		t.Fatalf("known_hosts harus berisi fingerprint: %q", string(raw))
	}
}
