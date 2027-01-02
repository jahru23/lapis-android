package sshdial

import (
	"bufio"
	"fmt"
	"net"
	"os"
	"path/filepath"
	"strings"
	"sync"

	xssh "golang.org/x/crypto/ssh"
)

// hostKeyStore menyimpan fingerprint host key SSH (Trust On First Use).
// File berformat: "<host:port> SHA256:<base64>" satu per baris.
type hostKeyStore struct {
	path string
	mu   sync.Mutex
}

// Penyimpanan in-memory dipakai saat KnownHostsFile kosong (CLI/test tanpa path).
var (
	memHostKeysMu sync.Mutex
	memHostKeys   = map[string]string{}
)

func loadKnownHosts(path string) (map[string]string, error) {
	out := map[string]string{}
	if path == "" {
		memHostKeysMu.Lock()
		defer memHostKeysMu.Unlock()
		for k, v := range memHostKeys {
			out[k] = v
		}
		return out, nil
	}
	f, err := os.Open(path)
	if err != nil {
		if os.IsNotExist(err) {
			return out, nil
		}
		return nil, err
	}
	defer f.Close()
	sc := bufio.NewScanner(f)
	for sc.Scan() {
		line := strings.TrimSpace(sc.Text())
		if line == "" || strings.HasPrefix(line, "#") {
			continue
		}
		fields := strings.Fields(line)
		if len(fields) < 2 {
			continue
		}
		out[fields[0]] = fields[1]
	}
	if err := sc.Err(); err != nil {
		return nil, err
	}
	return out, nil
}

func saveKnownHost(path, hostPort, fingerprint string) error {
	if path == "" {
		memHostKeysMu.Lock()
		memHostKeys[hostPort] = fingerprint
		memHostKeysMu.Unlock()
		return nil
	}
	if dir := filepath.Dir(path); dir != "" && dir != "." {
		if err := os.MkdirAll(dir, 0o700); err != nil {
			return err
		}
	}
	f, err := os.OpenFile(path, os.O_CREATE|os.O_WRONLY|os.O_APPEND, 0o600)
	if err != nil {
		return err
	}
	defer f.Close()
	_, err = fmt.Fprintf(f, "%s %s\n", hostPort, fingerprint)
	return err
}

// hostKeyCallback memverifikasi host key SSH dengan skema TOFU:
//   - host belum dikenal  → fingerprint disimpan lalu koneksi lanjut
//   - fingerprint sama    → lanjut
//   - fingerprint berbeda → koneksi ditolak (indikasi MITM / server diganti)
func hostKeyCallback(hostPort, path string, logf func(string, ...any)) (xssh.HostKeyCallback, error) {
	store := &hostKeyStore{path: path}
	return func(_ string, _ net.Addr, key xssh.PublicKey) error {
		fp := xssh.FingerprintSHA256(key)
		store.mu.Lock()
		defer store.mu.Unlock()
		known, err := loadKnownHosts(store.path)
		if err != nil {
			return fmt.Errorf("gagal membaca known_hosts SSH: %w", err)
		}
		prev, ok := known[hostPort]
		if !ok {
			if err := saveKnownHost(store.path, hostPort, fp); err != nil {
				return fmt.Errorf("gagal menyimpan host key SSH: %w", err)
			}
			logf("Host key SSH baru disimpan (TOFU) %s %s", hostPort, fp)
			return nil
		}
		if prev != fp {
			return fmt.Errorf(
				"host key SSH berubah untuk %s (sebelumnya %s, sekarang %s) — kemungkinan MITM, koneksi dibatalkan",
				hostPort, prev, fp,
			)
		}
		return nil
	}, nil
}
