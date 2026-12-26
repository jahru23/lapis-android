// Package engine membungkus engine Lapis untuk gomobile bind (AAR Android).
//
// Dengan `gomobile bind -javapkg=id.lapis ./mobile`, gomobile menghasilkan
// kelas `id.lapis.engine.Engine` dan antarmuka `id.lapis.engine.Listener`.
// Skrip `scripts/build-aar.sh` menambahkan kelas shim `id.lapis.engine.LapisCore`
// (lihat mobile/javashim) agar sesuai kontrak NativeEngine Kotlin.
package engine

import (
	"fmt"
	"sync"

	lapis "lapis.id/engine"
)

// Listener menerima log engine (diimplementasikan di Kotlin).
type Listener interface {
	OnLog(level string, tag string, message string)
}

var (
	mu  sync.Mutex
	eng *lapis.Engine
)

// Start memulai engine dengan JSON profil + settings dan membuka SOCKS5 lokal
// di 127.0.0.1:socksPort (0 = port acak). socksPort bertipe int32 agar
// gomobile memetakannya ke Java `int` (Go `int` menjadi Java `long`).
func Start(profileJSON string, settingsJSON string, socksPort int32, listener Listener) error {
	mu.Lock()
	defer mu.Unlock()
	if eng != nil {
		return fmt.Errorf("engine sudah berjalan")
	}
	var logf lapis.LogFunc
	if listener != nil {
		logf = func(level, tag, message string) {
			listener.OnLog(level, tag, message)
		}
	}
	e := lapis.New()
	if err := e.Start(profileJSON, settingsJSON, int(socksPort), logf); err != nil {
		return err
	}
	eng = e
	return nil
}

// Stop menghentikan engine yang sedang berjalan.
func Stop() error {
	mu.Lock()
	defer mu.Unlock()
	if eng == nil {
		return nil
	}
	err := eng.Stop()
	eng = nil
	return err
}

// Version mengembalikan versi engine.
func Version() string {
	return "0.1.0"
}
