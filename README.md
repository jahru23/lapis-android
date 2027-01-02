# Vexo Tunnel

Nama aplikasi: **Vexo Tunnel** (label launcher, header Beranda/Terhubung, halaman logo FigCraft). Repo, `applicationId`, dan keystore sengaja tidak berubah — `applicationId` tetap `id.lapis.vpn` dan signing memakai upload key yang sama agar update Google Play konsisten; yang berubah hanya nama tampilannya.

[![CI](https://github.com/jahru23/lapis-android/actions/workflows/ci.yml/badge.svg)](https://github.com/jahru23/lapis-android/actions/workflows/ci.yml)

Client VPN tunnel/inject untuk Android: **Xray** (VLESS/VMess/Trojan) dan **SSH tunnel** (Direct, Payload, SNI, Proxy) dengan payload HTTP, SNI/bug host, proxy lokal, dan UDPGW (BadVPN).

Desain: 14 layar light theme, font Inter + DejaVu Sans Mono, navbar 5 tab (Beranda, Server, Impor, Log, Profil), plus halaman **15 · Logo — 10 Versi** (10 konsep awal) dan **16 · Logo — Finalis 01 & 06** (10 turunan dari dua favorit). Logo final terpilih: **01A · Berlapis Klasik** — sudah dipakai sebagai launcher icon (`app/src/main/res/drawable/ic_launcher.xml`), PNG final di `exports/logo/finalis/logo-01A.png` pada repo desain. Mockup sumber: `/home/jae/lapis-vpn-design` (repo desain terpisah, tidak termasuk repo ini).

## Status v1.0.1 (jujur)

| Bagian | Status |
|---|---|
| UI 14 layar Compose | Terimplementasi; lolos kompilasi, unit test logika, dan smoke test emulator CI (launch, foreground, teks Beranda, tanpa FATAL) |
| Data (Room, DataStore, parser link, seed, cipher Keystore) | Terimplementasi, 23 unit test PASS; enkripsi Keystore & DataStore belum diuji runtime |
| Edit Xray per-profil (ala v2rayNG) | Terimplementasi (Dasar/Transport, Keamanan/Mux, field kondisional) + 37 unit test |
| SSH form + mode selector | Terimplementasi (Direct/Payload/SNI/Proxy) + 15 unit test |
| Go engine (`engine/`) | Xray config builder, SSH dialer chain, payload, UDPGW, SOCKS5, CLI — `go test ./...` PASS dengan mock server lokal; **belum diuji ke server VPN nyata** |
| AAR gomobile | `lapis-core.aar` arm64-v8a (API 26) berhasil di-build (CI membangunnya tiap run) |
| VpnService + TUN + hev-socks5-tunnel | Terkompilasi, hev native arm64-v8a + x86_64 ter-build; **belum diuji end-to-end di device** |
| Statistik traffic | `durationSec` + `downBps`/`upBps`/`totalBytes` dari `hev TProxyGetStats()` (tx/rx byte); belum diuji di device nyata |
| QR scanner | CameraX + ZXing terkompilasi; belum diuji dengan kamera nyata |
| Log | Ring buffer 500 + redaksi password/UUID/payload; UI terminal live |

### Batasan upstream xray-core v1.260327.0
- **H2** sudah dihapus di xray-core; JSON ditulis `network: h2` tapi gagal parse — gunakan XHTTP/WS.
- **`allowInsecure: true`** ditolak xray-core setelah 2026-06-01 (fitur dihapus upstream) — profil TLS dengan allowInsecure gagal start; gunakan sertifikat valid.
- Mux: `muxMaxReuseTimes`/`muxXudpMaxReuseTimes` tidak ada di Xray-core (diabaikan).
- UDP Xray dinonaktifkan di inbound SOCKS; UDP hanya untuk SSH via UDPGW.

### Batasan lain
- Engine native hanya `arm64-v8a`; di x86_64 (emulator) `NativeEngine` fallback ke `LoopbackEngine` (SOCKS5 loopback).
- `hev-socks5-tunnel` tersedia untuk arm64-v8a + x86_64.
- SSH: host key diverifikasi dengan skema TOFU (`filesDir/ssh_known_hosts`; perubahan key membatalkan koneksi); UDPGW IPv4 saja; payload `[ua]` statis; TLS min 1.2. Mode SNI/PAYLOAD/PROXY memakai `verifyCertificate=false` default (opsi produk).
- Build release tidak men-seed profil demo (seed hanya di build debug); release mulai kosong dan pengguna mengimpor profil sendiri.
- Fallback `LoopbackEngine` dan `NoopTun2Socks` hanya untuk build debug; di release kegagalan engine/TUN dilaporkan jujur (tidak ada status "Terhubung" palsu).
- `allowInsecure` dan transport H2 dihapus dari UI/engine karena sudah dihapus xray-core v1.260327.
- Room belum punya migrasi skema (`exportSchema=false`); field rahasia terenkripsi AndroidKeyStore, field lain plaintext di DB.
- Belum ada instrumented UI test; verifikasi runtime mengandalkan job `emulator-smoke` di CI (launch + cek crash + screenshot).

## Arsitektur

```
:app                  MainActivity, LapisApp (NavHost + bottom nav + izin VPN global), AppContainer
:core:model           model domain + interface repo/connection/importer + Routes + ProfileRules (Kotlin JVM)
:core:data            Room, DataStore, LinkParser (vless/vmess/trojan/JSON), Keystore cipher, seed 7 profil
:core:designsystem    theme, typography, komponen, ikon vektor, font
:core:engine          Engine interface, NativeEngine (AAR Go via reflection), LoopbackEngine
:core:vpn             LapisVpnService, VpnController/state machine, notifikasi, JNI hev-socks5-tunnel
:feature:main         layar 01–07 (Beranda, Server, Impor, Impor Xray + QR, Tinjau Xray, Edit Xray)
:feature:session      layar 08–14 (Impor SSH, Terhubung, Log, Profil, Pengaturan, Proxy & Opsi, UDPGW)
engine/               Go module lapis.id/engine: xray-core + SSH custom + UDPGW + SOCKS5 + CLI + test
```

Alur: `MainActivity` → `LapisApp` → `NavHost` (feature graphs) → `LapisDeps`. `VpnController.connect()` memeriksa izin VPN (`VpnService.prepare` diluncurkan dari `LapisApp`), menyalakan `LapisVpnService` (foreground `specialUse`) → `Engine.start(profile, settings)` → TUN + `hev-socks5-tunnel` → SOCKS5 lokal engine. Kill switch fail-closed: TUN tetap berdiri saat tunnel putus sampai user disconnect.

## Build lokal

Prasyarat: JDK 21, Android SDK platform 36 + build-tools 36.0.0, NDK 27.3.13750724, Go 1.26+, gomobile + gobind, Gradle wrapper 8.13 (sudah ada).

```bash
# 1. Engine Go + AAR
cd engine
go vet ./... && go test -count=1 ./...
go install golang.org/x/mobile/cmd/gomobile@latest
go install golang.org/x/mobile/cmd/gobind@latest
bash scripts/build-aar.sh          # → core/engine/libs/lapis-core.aar (arm64-v8a)

# 2. Android
cd ..
./gradlew :app:assembleDebug test  # APK: app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` berisi `sdk.dir` lokal (tidak di-commit). Tanpa AAR, modul `:core:engine` tetap bisa dikompilasi dan memakai `LoopbackEngine`.

## Release / Google Play

- Nama aplikasi: **Vexo Tunnel**. `applicationId` tetap `id.lapis.vpn`, `versionName` `1.0.1`, `versionCode` `2` (naikkan `versionCode` di setiap upload Play berikutnya).
- Pairing yang dikenali Google = `applicationId` + signing key yang sama. Upload key dibuat sekali dan **tidak pernah di-generate ulang**:
  - Keystore: `lapis-upload.jks` (alias `lapis`, RSA 2048, berlaku 10.000 hari) + `key.properties` di root project — keduanya **di-`.gitignore`, tidak pernah di-commit** (repo ini publik).
  - Backup lokal di luar repo: `/home/jae/lapis-release-backup/` (jaga file ini; hilang = tidak bisa update aplikasi dengan signing yang sama).
  - SHA-256 fingerprint sertifikat: `C5:D8:D1:61:B5:4E:00:C1:5B:55:4A:04:DD:01:CF:8A:E3:F7:B0:64:85:35:C5:96:CA:6A:50:EB:FD:1D:90:D8`
- `signingConfigs.release` di `app/build.gradle.kts` membaca `key.properties`; tanpa file itu build release menjadi unsigned (mode CI).
- Ukuran release ditekan di bawah 30 MB (hasil ukur v1.0.1: **APK 15 MB, AAB 18 MB**; sebelumnya 60/34 MB):
  - `libgojni.so` di-strip (`--strip-all`) saat AAR di-unpack di `core/engine` — 48,7 MB → 33,3 MB.
  - R8 + shrink-resources aktif dengan keep-rules eksplisit untuk kelas Go yang dimuat via reflection (`id.lapis.engine.*`, `go.Seq`) di `app/proguard-rules.pro` — dex 28,6 MB → 3,6 MB.
  - `useLegacyPackaging = true`: `.so` disimpan terkompresi di file APK (extract saat install). Ukuran file kecil, ukuran terinstall tetap ±37 MB (33 MB engine + dex + resources) — jujur saja ini ukuran engine Go-nya.
  - Catatan: runtime arm64 dengan R8 belum diuji di device nyata; CI menjalankan `bundleRelease` (termasuk R8) tiap run dan emulator smoke memakai debug build. Uji connect VPN di device sebelum rilis Play berikutnya.

```bash
./gradlew :app:assembleRelease :app:bundleRelease   # APK + AAB bertanda tangan
$ANDROID_HOME/build-tools/36.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

Upload ke Play Console memakai **`.aab`** (`app/build/outputs/bundle/release/app-release.aab`). Workflow `.github/workflows/release.yml` (manual, `workflow_dispatch`) membangun AAB/APK signed yang sama dari GitHub Secrets (`LAPIS_UPLOAD_KEYSTORE_B64`, `LAPIS_STORE_PASSWORD`, `LAPIS_KEY_PASSWORD`) — keystore tidak pernah lewat git.

## Audit

Laporan audit keamanan/fungsi/tampilan + status perbaikan: `docs/audit/2027-01-02-audit.md`.

## CI (GitHub Actions)

`.github/workflows/ci.yml`:
1. **go-engine** — `go vet`, `go test ./...`, build `lapis-core.aar` via gomobile, upload artifact.
2. **android** — unduh AAR, `./gradlew :app:assembleDebug test`, upload APK + laporan test.
3. **emulator-smoke** — emulator API 34 x86_64 (KVM): install APK, launch `MainActivity`, cek proses hidup, cek `FATAL EXCEPTION` di logcat, simpan screenshot + UI dump sebagai artifact.

## Test yang ada

- Go: 7 paket (`engine`, `config`, `model`, `payload`, `socks`, `ssh`, `udpgw`) — mock SSH/HTTP CONNECT/SOCKS5/TLS/UDPGW lokal.
- Kotlin JVM: `core:model` (6), `core:data` (23), `core:engine` (3), `core:vpn` (12), `feature:main` (37), `feature:session` (15).

## Atribusi & lisensi pihak ketiga

- Xray-core — MPL-2.0 (`github.com/xtls/xray-core`)
- hev-socks5-tunnel — MIT (`github.com/heiher/hev-socks5-tunnel`, sumber di `core/vpn/src/main/jni/hev-socks5-tunnel`)
- AndroidX / Compose / CameraX — Apache-2.0; ZXing core — Apache-2.0
- `golang.org/x/crypto/ssh` — BSD-3-Clause
- Font Inter — SIL OFL 1.1; DejaVu Sans Mono — Bitstream Vera/DejaVu license

Tidak memakai libXray (LGPL) maupun sing-box (GPL). Kode aplikasi Lapis belum diberi lisensi terbuka (hubungi pemilik repo).
