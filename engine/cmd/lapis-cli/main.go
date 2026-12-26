// lapis-cli menjalankan engine Lapis dari file JSON profil + settings.
//
// Contoh:
//
//	lapis-cli -profile profile.json -settings settings.json -socks 10808
package main

import (
	"flag"
	"fmt"
	"os"
	"os/signal"
	"strings"
	"syscall"
	"time"

	"lapis.id/engine"
)

func main() {
	profilePath := flag.String("profile", "", "path file JSON profil (wajib)")
	settingsPath := flag.String("settings", "", "path file JSON settings (opsional)")
	socksPort := flag.Int("socks", 10808, "port SOCKS5 lokal di 127.0.0.1 (0 = acak)")
	flag.Parse()

	if strings.TrimSpace(*profilePath) == "" {
		fmt.Fprintln(os.Stderr, "lapis-cli: -profile wajib diisi")
		flag.Usage()
		os.Exit(2)
	}
	profileJSON, err := os.ReadFile(*profilePath)
	if err != nil {
		fmt.Fprintf(os.Stderr, "lapis-cli: gagal membaca profil: %v\n", err)
		os.Exit(1)
	}
	settingsJSON := []byte("")
	if strings.TrimSpace(*settingsPath) != "" {
		settingsJSON, err = os.ReadFile(*settingsPath)
		if err != nil {
			fmt.Fprintf(os.Stderr, "lapis-cli: gagal membaca settings: %v\n", err)
			os.Exit(1)
		}
	}

	logf := func(level, tag, message string) {
		fmt.Printf("%s [%s] %s: %s\n", time.Now().Format("15:04:05.000"), level, tag, message)
	}

	eng := engine.New()
	if err := eng.Start(string(profileJSON), string(settingsJSON), *socksPort, logf); err != nil {
		fmt.Fprintf(os.Stderr, "lapis-cli: gagal memulai engine: %v\n", err)
		os.Exit(1)
	}
	fmt.Printf("SOCKS5 lokal: %s\n", eng.SocksAddr())

	sigCh := make(chan os.Signal, 1)
	signal.Notify(sigCh, os.Interrupt, syscall.SIGTERM)
	<-sigCh
	_ = eng.Stop()
}
