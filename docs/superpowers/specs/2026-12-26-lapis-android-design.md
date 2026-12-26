# Lapis Android — Design Spec (MVP v0.1)

Tanggal: 2026-12-26
Mockup sumber: `/home/jae/lapis-vpn-design` (14 layar, `lapis-vpn.figcraft`, PNG di `exports/`)

## Tujuan

Membangun aplikasi Android pertama Lapis: client VPN tunnel/inject untuk pasar Indonesia, dengan 14 layar sesuai mockup, profil Xray + SSH, import link/JSON/QR, edit profil Xray ala v2rayNG, dan engine tunnel yang siap dikembangkan jangka panjang.

## Keputusan yang sudah dikunci

- **UI:** Kotlin + Jetpack Compose + Material 3, satu Activity, Navigation Compose. Font Inter (UI) + DejaVu Sans Mono (payload/log/nilai teknis). Light theme sesuai token mockup.
- **Engine:** Go (`engine/`, modul `lapis-core`) berisi `xray-core` (MPL-2.0) + SSH custom (`golang.org/x/crypto/ssh`) + UDPGW. Dibungkus `gomobile` menjadi AAR. Di Kotlin, engine diakses lewat interface `Engine`; ada fallback `LoopbackEngine` bila AAR belum tersedia.
- **VPN:** `VpnService` foreground (`specialUse`, `BIND_VPN_SERVICE`), `hev-socks5-tunnel` (MIT) via JNI untuk TUN→SOCKS5, fail-closed kill switch.
- **Data:** Room (profil) + DataStore Preferences (pengaturan) + parser link di Kotlin. Password SSH disimpan terenkripsi (AES-GCM key di Android Keystore), `allowBackup=false`.
- **DI:** manual (`AppContainer`) untuk MVP; Hilt bisa ditambahkan kemudian.
- **Lisensi:** hanya dependensi permissive/MPL: xray-core MPL-2.0, hev MIT, AndroidX/CameraX/ZXing Apache-2.0, Go SSH BSD. Tidak memakai libXray LGPL atau sing-box GPL.

## Aturan produk (dari mockup final)

- Mode SSH eksklusif dipilih dari selector "Mode SSH": Direct, Payload, SNI, Proxy.
  - Direct: akun SSH saja.
  - Payload: payload HTTP; SNI opsional.
  - SNI: SNI/bug host + toggle "Verifikasi sertifikat" (default nonaktif); selalu TLS.
  - Proxy: payload HTTP + Proxy/Bug host dalam satu halaman; SNI opsional.
- SSH hanya password (tanpa private key). Proxy menerima `bug:port` atau bug host saja → port default `8080`.
- Xray: VLESS/VMess/Trojan; import `vless://`, `vmess://`, `trojan://`, JSON, QR. Edit per-profil mengikuti struktur v2rayNG: Dasar/Transport + Keamanan/Mux.
- Tidak ada toggle TLS global dan tidak ada DNS di pengaturan. TLS mengikuti profil.
- UDPGW global untuk SSH (default nonaktif, `127.0.0.1:7300`), tidak berlaku untuk Xray.
- Tidak ada split tunneling.
- Navbar 5 tab: Beranda, Server, Impor, Log, Profil. Log bisa dibuka kapan pun; baris WARN UDPGW punya aksi "Atur".
- Tanpa CTA besar "simpan": simpan di header, perubahan pengaturan auto-save.
- Log tidak boleh memuat password, UUID, atau isi payload penuh.

## Layar (14)

01 Beranda · 02 Server · 03 Impor · 04 Impor Xray (tempel + tombol Pindai QR) · 05 Tinjau Xray · 06 Edit Xray — Dasar & Transport · 07 Edit Xray — Keamanan & Mux · 08 Impor SSH · 09 Terhubung · 10 Log Koneksi · 11 Profil · 12 Pengaturan · 13 Proxy & Opsi Tunnel · 14 UDPGW & BadVPN.

## Arsitektur modul

```
:app                  MainActivity, NavHost, AppContainer, bottom nav shell
:core:model           model domain + interface repository/connection/importer (Kotlin JVM)
:core:data            Room, DataStore, parser, repository impl, seed, secret cipher
:core:designsystem    theme, typography, komponen, ikon, font
:core:engine          Engine interface, NativeEngine (AAR via reflection), LoopbackEngine
:core:vpn             LapisVpnService, VpnController, notifikasi, JNI hev
:feature:main         layar 01–07 + ViewModel
:feature:session      layar 08–14 + ViewModel
engine/               Go module lapis-core + CLI + test
```

## Alur data

`MainActivity` → `LapisApp(deps)` → `NavHost` (route di `:app`). Feature menerima `LapisDeps` (interface di `:core:model`) lewat parameter composable. `AppContainer` membuat implementasi `:core:data` dan `:core:vpn`. `ConnectionManager.connect()` memeriksa izin VPN; UI meluncurkan `VpnService.prepare` lalu memanggil `onVpnPermissionResult`. `VpnController` menyalakan `LapisVpnService` → `Engine.start(profile, settings)` → TUN + tun2socks → local SOCKS5.

## Non-goals MVP

- Subscription URL, routing rules, split tunneling, iOS/desktop, Play Store release, akun/login nyata, pembayaran.
- Varian UI untuk VMess/Trojan/Reality/KCP tidak digambar sebagai layar terpisah; field muncul kondisional di layar edit yang sama.
- Verifikasi koneksi ke server VPN nyata di CI (butuh kredensial); engine diuji dengan mock server lokal.
