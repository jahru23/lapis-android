# Lapis Go Engine (`lapis.id/engine`)

Engine tunnel Lapis untuk Android/CLI: Xray-core (VLESS/VMess/Trojan) + SSH custom
(password-only, mode Direct/Payload/SNI/Proxy) + klien UDPGW badvpn + server
SOCKS5 lokal. Dibungkus gomobile menjadi `core/engine/libs/lapis-core.aar`.

## Struktur

```
engine/
  engine.go                 API publik: Profile, Settings, Engine{Start,Stop,SocksAddr},
                            BuildXrayConfig, ExpandPayload, DialSSH, StartUDPGW
  internal/model/           struct JSON camelCase (mirror XrayProfile/SshProfile/AppSettings)
  internal/config/          BuildXrayConfig -> JSON config Xray-core
  internal/payload/         ExpandPayload placeholder HTTP injector
  internal/ssh/             rantai dial TCP -> proxy HTTP CONNECT/SOCKS5 -> payload -> TLS/SNI -> SSH
  internal/udpgw/           framing badvpn-udpgw (packetproto 2-byte BE + header flags/conid/addr)
  internal/socks/           server SOCKS5 (TCP CONNECT, UDP ASSOCIATE via UDPGW)
  cmd/lapis-cli/            CLI smoke test
  mobile/                   paket gomobile (nama paket Go `engine` -> Java `id.lapis.engine.Engine`)
    javashim/               kelas Java `id.lapis.engine.LapisCore` (Start/Stop) untuk NativeEngine Kotlin
  scripts/build-aar.sh      build AAR + suntik shim
  ../core/engine/libs/lapis-core.aar   hasil build (arm64-v8a, androidapi 26)
```

## Test & verifikasi

```fish
cd /home/jae/Development/lapis-android/engine
set -x PATH "$HOME/.local/bin" $PATH
set -x GOTOOLCHAIN auto
set -x GOMAXPROCS 2
go vet ./...
go test ./...
```

Semua test memakai mock server lokal (SSH server x/crypto/ssh, HTTP CONNECT proxy,
SOCKS5 proxy, TLS self-signed, TCP echo, UDPGW TCP echo) — tidak butuh server VPN nyata.

Cakupan test:
- `internal/model`: default JSON ala data class Kotlin, deteksi tipe SSH/Xray, normalizeProxy.
- `internal/payload`: semua placeholder `[host] [host_port] [port] [crlf] [ua] [protocol] [netData]`, case-insensitive.
- `internal/config`: VLESS WS/TLS+Mux+SNI+ALPN, VMess security, Trojan, Reality, TCP+HTTP header,
  HTTPUpgrade, XHTTP, validasi error; config diparse dengan `xray-core/infra/conf/serial`.
- `internal/ssh`: Direct, Payload, SNI (self-signed, cek SNI terkirim & verifyCertificate=true gagal),
  Proxy HTTP CONNECT, Proxy SOCKS5, proxy 407, password salah (error tidak membocorkan password).
- `internal/udpgw`: byte framing keepalive & IPv4/IPv6, Send/Receive lewat mock server, keepalive berkala.
- `internal/socks`: CONNECT + echo, domain, BIND ditolak, UDP ASSOCIATE ditolak (kode 7) saat UDPGW off,
  UDP ASSOCIATE via gateway palsu (header SOCKS5 UDP), koneksi kontrol ditutup -> gateway ditutup.
- `engine_test.go`: Engine SSH Direct via SOCKS + JSON camelCase, UDPGW end-to-end via channel SSH,
  Xray Start/Stop (xray-core benar-benar start), error handling, log tanpa password/UUID.

## CLI

```fish
cd /home/jae/Development/lapis-android/engine
go build -o lapis-cli ./cmd/lapis-cli
./lapis-cli -profile profile.json -settings settings.json -socks 10808
```

`-socks 0` memilih port bebas dan mencetaknya. Log ke stdout dengan format
`HH:mm:ss.SSS [LEVEL] tag: pesan`. Ctrl-C menghentikan engine.

## Build AAR

```fish
cd /home/jae/Development/lapis-android/engine
bash scripts/build-aar.sh
```

Skrip menjalankan:

```
gomobile bind -v -javapkg=id.lapis -target=android/arm64 -androidapi 26 -trimpath \
  -o ../core/engine/libs/lapis-core.aar ./mobile
```

lalu menyuntikkan `id.lapis.engine.LapisCore` (shim tipis yang memanggil
`id.lapis.engine.Engine.start/stop`) ke `classes.jar` di dalam AAR, sehingga cocok
dengan `NativeEngine.kt` (`id.lapis.engine.LapisCore.Start(String, String, int, Listener)`,
`Stop()`, `id.lapis.engine.Listener`). `Start` di Go memakai `socksPort int32` karena
gomobile memetakan Go `int` ke Java `long`, sedangkan `int32` ke Java `int`.

Status: **AAR berhasil dibangun** (arm64-v8a, ~23 MB, berisi `libgojni.so`).
Diverifikasi dengan `javap` dan `unzip -t`; belum diuji di perangkat/emulator Android
maupun lewat build Gradle.

## Keterbatasan jujur

- **Xray H2:** xray-core v1.260327.0 menghapus transport HTTP/2 murni
  (`network: "h2"` ditolak `serial.LoadJSONConfig`). `BuildXrayConfig` tetap menulis
  `network: "h2"` sesuai model profil, tetapi memulai Xray dengan profil H2 akan gagal;
  gunakan XHTTP.
- **Xray allowInsecure:** field `allowInsecure` ditulis ke JSON, tetapi xray-core
  v1.260327.0 menolak `allowInsecure: true` setelah 2026-06-01 (fitur dihapus upstream).
  Profil TLS dengan `allowInsecure=true` akan gagal saat config diparse xray-core.
- **Xray mux:** hanya `muxMaxInnerConns` (concurrency), `muxXudpMaxInnerConns`
  (xudpConcurrency), dan `muxUdp443` (xudpProxyUDP443) yang dipetakan. `muxMaxReuseTimes`
  dan `muxXudpMaxReuseTimes` tidak punya field di config Xray-core dan diabaikan. Mux tidak
  ditulis untuk Trojan.
- **UDP Xray:** inbound SOCKS Xray memakai `udp: false`; UDP hanya didukung untuk profil
  SSH lewat UDPGW.
- **SSH host key:** tidak diverifikasi (`InsecureIgnoreHostKey`) — MVP, sama seperti klien
  inject umum.
- **SSH mode:** `DIRECT` mengabaikan SNI/payload; `SNI` selalu TLS dan wajib SNI;
  `PAYLOAD`/`PROXY` melakukan TLS bila SNI diisi; `PROXY` memakai payload + proxy
  (HTTP CONNECT default, atau SOCKS5) dengan port default 8080. TLS minimal versi 1.2.
  `verifyCertificate` default false (InsecureSkipVerify).
- **Payload:** `[netData]` menjadi string kosong, `[protocol]` = `HTTP/1.1`, `[ua]` = User-Agent
  Android Chrome statis. Setelah payload HTTP dikirim, engine menunggu header respons HTTP
  maksimal 4 detik (timeout tidak fatal; error dilaporkan oleh langkah TLS/SSH berikutnya).
- **UDPGW:** satu channel SSH `direct-tcpip` per asosiasi UDP SOCKS, keepalive 8 detik
  (server badvpn memutus setelah 20 detik idle). Hanya socket UDP lokal IPv4
  (`127.0.0.1`). Datagram dengan ATYP domain di-resolve lokal via resolver sistem
  (potensi DNS leak); FRAG tidak didukung (diabaikan).
- **Log:** engine tidak mencatat password, UUID, atau isi payload; pesan error SSH tidak
  memuat password. Log internal xray-core sendiri bisa muncul di stderr (level warning).
- **Mobile/AAR:** hanya `android/arm64` API 26. Paket `mobile` tidak punya unit test khusus;
  shim Java hanya diverifikasi dengan `javap`, belum dijalankan di Android.
- Belum ada verifikasi koneksi ke server VPN nyata (butuh kredensial).
