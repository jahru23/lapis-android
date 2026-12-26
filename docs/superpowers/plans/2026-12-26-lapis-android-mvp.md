# Lapis Android MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Aplikasi Android Lapis v0.1 yang bisa di-build: 14 layar sesuai mockup, profil Xray + SSH (Room), import link/JSON/QR, edit Xray per-profil, pengaturan, log, engine Go (`xray-core` + SSH + UDPGW) dan `VpnService` dengan fallback yang jujur bila AAR/native belum siap.

**Architecture:** Kotlin + Compose di `:app` + `:feature:main` + `:feature:session` + `:core:designsystem`; kontrak domain di `:core:model` (JVM); implementasi data di `:core:data`; engine Go `lapis-core` dibungkus AAR dan diakses lewat `:core:engine`; `VpnService` di `:core:vpn`. Feature hanya bergantung pada `:core:model` dan `:core:designsystem`; `:app` yang menyambungkan semuanya lewat `LapisDeps` dan `NavHost`.

**Tech Stack:** Kotlin 2.2.20, AGP 8.13.2, Gradle 8.13, Compose BOM 2025.12.01, Material 3, Navigation Compose 2.9.0, Room 2.8.5 + KSP, DataStore 1.3.0, kotlinx.serialization 1.10.0, CameraX 1.5.0, ZXing core 3.5.3, Go 1.26+ (`xray-core` v1.260327.0, `golang.org/x/crypto/ssh`), gomobile, NDK 27.3, `hev-socks5-tunnel` (MIT).

**Spec:** `docs/superpowers/specs/2026-12-26-lapis-android-design.md`

## Global Constraints

- `applicationId` / namespace app: `id.lapis.vpn`; package modul: `id.lapis.vpn.model`, `.data`, `.designsystem`, `.engine`, `.vpn`, `.feature.main`, `.feature.session`.
- `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, JDK 21 (`JAVA_HOME=/usr/lib/jvm/java-21-openjdk`).
- `ANDROID_HOME=/home/jae/Android/Sdk`; NDK `27.3.13750724`; Go di `~/.local/bin/go` dengan `GOTOOLCHAIN=auto`.
- Warna: bg `#F4F6F2`, ink `#0D1F19`, ink2 `#33473F`, muted `#74857D`, line `#E1E9E3`, primary `#0C8F62`, primaryDark `#0A6B4A`, mint `#DDF3E7`, mint2 `#ECF8F1`, lime `#C9F26B`, amber `#B7791F`, amberSoft `#FDF1DC`, violet `#6553F4`, violetSoft `#EEECFF`, blue `#2D7FF9`, blueSoft `#E9F1FF`, blueDark `#1B5FC9`, soft `#EEF3EE`, dark `#0E2A22`.
- Font: Inter untuk UI; DejaVu Sans Mono untuk payload, log, nilai teknis.
- Aturan produk: mode SSH `DIRECT/PAYLOAD/SNI/PROXY`; SSH password-only; proxy `bug:port` atau bug → port `8080`; SNI mode selalu TLS dengan `verifyCertificate=false` default; tidak ada TLS/DNS global; UDPGW global default nonaktif `127.0.0.1:7300`; tanpa split tunneling; log tanpa password/UUID/isi payload penuh.
- Dilarang: libXray (LGPL), sing-box (GPL), JSch. Jangan menyalin kode v2rayNG (GPL).
- Semua build Gradle pakai `./gradlew` (wrapper lokal, Gradle 8.13). Jangan menaikkan versi dependency tanpa alasan.
- Jangan mengubah file di luar kepemilikan modul masing-masing agen.

## Review Focus

1. **Parser link rusak/aneh:** `vless://` dengan query percent-encoded (`path=%2Fws`), `vmess://` base64 tanpa padding, `trojan://` dengan password berisi `@`/`:`, input sampah → harus `Failure`, bukan crash.
2. **Field kondisional Xray:** pindah protocol/network/security harus menyembunyikan/menampilkan field yang benar dan tidak mengirim field yang tidak relevan (mis. `flow` untuk VMess, `allowInsecure` untuk Reality).
3. **Proxy tanpa port:** `m.facebook.com` → `m.facebook.com:8080`; `bug:1234` tetap; spasi dipangkas; input kosong di mode Proxy harus ditolak dengan pesan, bukan diam-diam memakai default.
4. **Izin VPN ditolak / service dimatikan sistem:** state kembali ke `Disconnected`/`Failed`, tidak stuck `Connecting`; kill switch aktif tidak menutup TUN saat tunnel putus (fail-closed), dan `disconnect()` selalu membersihkan TUN + engine.
5. **UDP saat UDPGW nonaktif:** engine harus menolak/mengabaikan UDP, bukan mengirimnya tanpa gateway; saat aktif, hanya lewat channel SSH ke `udpgwHost:udpgwPort`.
6. **Rahasia di log:** password SSH, UUID, dan payload lengkap tidak boleh muncul di `LogRepository` maupun file log.

---

## Kontrak bersama (sudah ada di scaffold, jangan diubah tanpa koordinasi)

### `:core:model` (`id.lapis.vpn.model`)

```kotlin
enum class ProfileType { XRAY, SSH }
enum class SshMode { DIRECT, PAYLOAD, SNI, PROXY }
enum class ProxyType { HTTP, SOCKS5 }
enum class XrayProtocol(val label: String) { VLESS("VLESS"), VMESS("VMess"), TROJAN("Trojan") }
enum class XrayNetwork(val label: String, val value: String) { TCP, WS, GRPC, HTTPUPGRADE, XHTTP, H2 }
enum class XraySecurity(val label: String, val value: String) { NONE, TLS, REALITY }
enum class LogLevel { INFO, OK, WARN, ERROR }

sealed interface Profile { val id: String; val name: String; val type: ProfileType; val latencyMs: Int? }

data class XrayProfile(
  override val id: String, override val name: String, val address: String, val port: Int,
  val protocol: XrayProtocol = XrayProtocol.VLESS, val uuid: String = "", val password: String = "",
  val encryption: String = "none", val vmessSecurity: String = "auto", val flow: String = "",
  val network: XrayNetwork = XrayNetwork.WS, val host: String = "", val path: String = "",
  val headerType: String = "none", val grpcMode: String = "gun", val serviceName: String = "",
  val authority: String = "", val xhttpMode: String = "auto",
  val security: XraySecurity = XraySecurity.TLS, val sni: String = "", val fingerprint: String = "chrome",
  val alpn: String = "", val allowInsecure: Boolean = false,
  val publicKey: String = "", val shortId: String = "", val spiderX: String = "", val mldsa65Verify: String = "",
  val muxEnabled: Boolean = false, val muxMaxInnerConns: Int = 8, val muxMaxReuseTimes: Int? = null,
  val muxXudpMaxInnerConns: Int = 8, val muxXudpMaxReuseTimes: Int? = null, val muxXudpProxyUdp443: String = "reject",
  override val latencyMs: Int? = null,
) : Profile { override val type get() = ProfileType.XRAY }

data class SshProfile(
  override val id: String, override val name: String, val host: String, val port: Int = 443,
  val username: String, val password: String, val mode: SshMode = SshMode.DIRECT,
  val payload: String = ProfileRules.DEFAULT_PAYLOAD, val sni: String = "", val verifyCertificate: Boolean = false,
  val proxyType: ProxyType = ProxyType.HTTP, val proxy: String = "", override val latencyMs: Int? = null,
) : Profile { override val type get() = ProfileType.SSH }

data class AppSettings(
  val proxyType: ProxyType = ProxyType.HTTP, val proxyDefault: String = "127.0.0.1:8080",
  val compressionEnabled: Boolean = true, val sshBits: Int = 0, val autoReconnect: Boolean = true,
  val autoConnect: Boolean = true, val killSwitch: Boolean = true,
  val udpgwEnabled: Boolean = false, val udpgwHost: String = "127.0.0.1", val udpgwPort: Int = 7300,
)

data class SessionStats(val durationSec: Long = 0, val downBps: Long = 0, val upBps: Long = 0, val totalBytes: Long = 0)
data class LogEntry(val timestampMs: Long, val level: LogLevel, val tag: String, val message: String)

sealed interface ConnectionState {
  data object Disconnected : ConnectionState
  data class Connecting(val profileName: String) : ConnectionState
  data class Connected(val profileId: String, val profileName: String, val modeLabel: String, val sinceEpochMs: Long) : ConnectionState
  data class Disconnecting(val profileName: String) : ConnectionState
  data class Failed(val profileName: String, val message: String) : ConnectionState
}

sealed interface ImportResult { data class Success(val profile: XrayProfile) : ImportResult; data class Failure(val message: String) : ImportResult }

interface ProfileRepository { val profiles: StateFlow<List<Profile>>; val activeProfile: StateFlow<Profile?>; suspend fun seedIfEmpty(); suspend fun get(id: String): Profile?; suspend fun upsert(profile: Profile); suspend fun delete(id: String); suspend fun setActive(id: String) }
interface SettingsRepository { val settings: StateFlow<AppSettings>; suspend fun update(transform: (AppSettings) -> AppSettings); suspend fun resetTunnelDefaults() }
interface LogRepository { val entries: StateFlow<List<LogEntry>>; fun append(level: LogLevel, tag: String, message: String); fun clear() }
interface XrayImporter { fun parse(input: String, fallbackName: String = "SG Xray"): ImportResult }

interface ConnectionManager {
  val state: StateFlow<ConnectionState>
  val stats: StateFlow<SessionStats>
  val needsVpnPermission: StateFlow<Boolean>
  suspend fun connect(); suspend fun disconnect(); suspend fun toggle(); fun onVpnPermissionResult(granted: Boolean)
}

data class LapisDeps(val profiles: ProfileRepository, val settings: SettingsRepository, val logs: LogRepository, val connection: ConnectionManager, val importer: XrayImporter)

object Routes { /* BERANDA, SERVER, IMPOR, IMPOR_XRAY, IMPOR_SSH, LOG, PROFIL, PENGATURAN, PROXY_OPSI, UDPGW + tinjauXray(id), editXray(id, part) */ }
object ProfileRules { /* DEFAULT_PAYLOAD, DEFAULT_PROXY_PORT=8080, UDPGW_COMMAND, normalizeProxy(input): String, effectiveProxyHostPort(profile, settings): String, modeLabel(profile): String, summary(profile): String */ }
```

### `:core:designsystem` (`id.lapis.vpn.designsystem`)

`LapisTheme { ... }`, `LapisColors`/`LocalLapisColors`, `LapisType`, `LapisCard`, `LapisToggle`, `LapisField`, `LapisDropdownField`, `LapisSectionLabel`, `LapisBackHeader`, `LapisPageHeader`, `LapisBottomNav(active: LapisTab, onSelect: (LapisTab) -> Unit)`, `LapisIcon(icon: LapisIcon, tint, size)`, `LapisPill`, `LapisPrimaryButton`, `LapisSecondaryButton`, `LapisTerminalPanel`, `LapisPowerButton`, `LapisFlag(code)`. Detail signature ada di file scaffold; jangan ubah API publiknya (boleh tambah komponen di modul feature masing-masing).

### `:core:data` (`id.lapis.vpn.data`)

```kotlin
class LapisData(context: Context) {
  val profiles: ProfileRepository; val settings: SettingsRepository; val logs: LogRepository; val importer: XrayImporter
  suspend fun seedIfNeeded()
}
```

### `:feature:main` / `:feature:session`

```kotlin
fun NavGraphBuilder.MainNavGraph(navController: NavHostController, deps: LapisDeps)     // feature:main
fun NavGraphBuilder.SessionNavGraph(navController: NavHostController, deps: LapisDeps)  // feature:session
```

Kedua graph mendaftarkan route dari `Routes` memakai `composable(Routes.X) { ... }`; navigasi ke layar lain memakai `navController.navigate(...)`.

---

## Workstream A — Go engine (`engine/`)

**Files:** `engine/go.mod`, `engine/cmd/lapis-cli/main.go`, `engine/internal/config/xray.go`, `engine/internal/ssh/…`, `engine/internal/payload/…`, `engine/internal/udpgw/…`, `engine/internal/socks/…`, `engine/engine.go`, `engine/*_test.go`, `engine/README.md`, `core/engine/libs/lapis-core.aar` (hasil build, opsional).

**Interfaces (Go):**
- `type Profile struct` — mirror `XrayProfile` + `SshProfile` (JSON tag camelCase sama dengan field Kotlin), `type Settings struct` — mirror `AppSettings`.
- `func BuildXrayConfig(p Profile, s Settings, socksPort int) ([]byte, error)`
- `func ExpandPayload(tpl string, host string, port int) string`
- `func DialSSH(p Profile, s Settings, dialer DialFunc) (ssh.Conn, error)` — rantai TCP → proxy → payload → TLS/SNI → SSH; password only.
- `func StartUDPGW(conn ssh.Conn, host string, port int) (Gateway, error)` + framing badvpn-udpgw.
- `func StartSocks(addr string, handler Handler) error` (TCP CONNECT + UDP ASSOCIATE).

**Tasks:**
- [ ] Tulis test dulu untuk `ExpandPayload` (placeholder `[host]`, `[host_port]`, `[crlf]`, `[ua]`, `[protocol]`, `[port]`, `[netData]`), `BuildXrayConfig` (VLESS WS/TLS + Mux + SNI; VMess security; Trojan password; Reality), `DialSSH` dengan mock TCP server (Direct, Payload, SNI via TLS test cert, Proxy CONNECT), `udpgw` framing (keepalive + datagram) dan `socks` (CONNECT + UDP reject saat UDPGW off). `go test ./...` harus PASS.
- [ ] Implementasi minimal sampai test PASS; pakai `xray-core` sebagai library (inbound SOCKS + outbound config via `infra/conf/serial`), `golang.org/x/crypto/ssh`.
- [ ] CLI: `lapis-cli -profile profile.json -settings settings.json` mencetak log ke stdout, membuka SOCKS5 lokal; dipakai untuk smoke test manual.
- [ ] Coba `gomobile bind -target=android/arm64 -androidapi 26 -trimpath -o core/engine/libs/lapis-core.aar ./mobile` (paket `mobile` dengan API sederhana `Start(profileJSON, settingsJSON string, socksPort int, listener Listener) error`, `Stop()`). Jika gagal karena toolchain, catat di `engine/README.md`; jangan palsukan AAR.
- [ ] `go vet ./...` dan `go test ./...` bersih; commit.

## Workstream B — Data (`:core:data`)

**Files:** `core/data/build.gradle.kts` (sudah ada), `core/data/src/main/kotlin/id/lapis/vpn/data/**`, `core/data/src/test/kotlin/id/lapis/vpn/data/**`.

**Tasks:**
- [ ] Parser (`LinkParser`): `vless://uuid@host:port?encryption=none&security=tls&sni=…&type=ws&host=…&path=%2Fws#Nama` → `XrayProfile`; `vmess://base64(json)` → VMess; `trojan://password@host:port?…` → Trojan; JSON Xray (outbounds[0].settings) → profil; error message Indonesia untuk input invalid. Test: link contoh mockup menghasilkan `name="SG Xray"`, `address="sg01.lapis.net"`, `port=443`, `uuid="8f3c2a1e-4b7d-4e2a-9c1f-6a2b7d8e9f01"`, `network=WS`, `security=TLS`, `sni="www.cloudflare.com"`, `host="sg01.lapis.net"`, `path="/ws"`; base64 tanpa padding; input sampah → `Failure`.
- [ ] `ProfileRules.normalizeProxy`: `" m.facebook.com "` → `"m.facebook.com:8080"`, `"bug:1234"` → `"bug:1234"`, `""` → `""`; `effectiveProxyHostPort` pakai proxy profil atau `settings.proxyDefault`; test di `:core:model` atau `:core:data`.
- [ ] Room: entity tunggal `profiles` (kolom semua field + `type`), DAO, `LapisDatabase` versi 1; mapping ke `Profile` sealed. `SecretCipher` AES-GCM dengan key Android Keystore (alias `lapis.secret`), enkripsi `password` SSH + `uuid`/`password` Xray saat simpan; fallback plain hanya di JVM test lewat constructor `SecretCipher.Fake`.
- [ ] `RoomProfileRepository`, `DataStoreSettingsRepository` (default `AppSettings()`), `InMemoryLogRepository` (maks 500 entri, ring buffer), `LapisData`.
- [ ] Seed: `sg-inject` (SSH PROXY, `SG Inject`, host `sg01.lapis.net`, port 443, user `lapis-sg`, password `rahasia123`, payload default, proxy `m.facebook.com:8080`, latency 24, aktif), `sg-xray` (Xray VLESS WS/TLS sesuai link mockup, latency 28), `sg-sni` (SSH SNI `m.facebook.com`, latency 42), `rumah-ubuntu` (SSH DIRECT), `jakarta-02` (SSH DIRECT, 12), `tokyo-03` (Xray VLESS WS/TLS, 54), `frankfurt-01` (SSH DIRECT, 162). `seedIfEmpty()` idempoten.
- [ ] Test JVM: parser, normalizeProxy, mapping round-trip, default settings, seed idempotent (pakai fake/room in-memory jika memungkinkan; minimal unit test untuk parser + cipher fake). Jalankan `./gradlew :core:data:testDebugUnitTest`; commit.

## Workstream C — Layar 01–07 (`:feature:main`)

**Files:** `feature/main/build.gradle.kts`, `feature/main/src/main/AndroidManifest.xml` (kamera), `feature/main/src/main/kotlin/id/lapis/vpn/feature/main/**`.

**Tasks:**
- [ ] `MainNavGraph`: daftarkan route `Routes.BERANDA, SERVER, IMPOR, IMPOR_XRAY, TINJAU_XRAY, EDIT_XRAY`; `EditXrayScreen` menerima `part` = `"dasar"` atau `"keamanan"`; `TinjauXrayScreen` dan `EditXrayScreen` menerima `profileId`.
- [ ] 01 Beranda: logo, avatar, status "Belum terhubung"/"Terhubung", `LapisPowerButton` → `deps.connection.toggle()`; kartu akses cepat Impor Xray / Impor SSH; profil terakhir (`activeProfile`) dengan latensi; tidak ada teks "Siap inject"/"Siap terhubung".
- [ ] 02 Server: search field (filter nama/host), chip Semua/Xray/SSH/Favorit, daftar profil dari `deps.profiles.profiles`, baris Xray punya ikon pensil → `editXray(id)`, tap baris → `setActive` + kembali ke Beranda; baris SSH chevron → `imporSsh` (edit) atau pilih.
- [ ] 03 Impor: dua kartu Xray & SSH Tunnel; tombol Clipboard (baca clipboard → `imporXray` dengan teks terisi) dan Pilih file (ACTION_OPEN_DOCUMENT text/*); navigasi ke `IMPOR_XRAY` / `IMPOR_SSH`.
- [ ] 04 Impor Xray: textarea, chip `vless://`, tombol Tempel, tombol Pindai QR full-width (CameraX + ZXing, minta izin CAMERA; hasil scan mengisi textarea), validasi live via `deps.importer.parse`, nama profil; header `Lanjut` → simpan draft lalu `tinjauXray(id)`; tombol Bersihkan.
- [ ] 05 Tinjau Xray: ringkasan profil, detail koneksi (Alamat, Port, Protokol, Transport, Keamanan, SNI, Path, UUID tersamar `8f3c…9f01`), tombol salin, toggle "Jadikan profil utama" (`setActive`), header `Simpan` → kembali ke Server.
- [ ] 06/07 Edit Xray: form sesuai mockup + aturan kondisional: VLESS (UUID, Enkripsi, Flow), VMess (UUID, Security), Trojan (Password, tanpa Mux); Network WS/HTTPUPGRADE/H2 → Host+Path; TCP → Header type+Host+Path; GRPC → Mode+Authority+ServiceName; XHTTP → Mode+Host+Path; Security TLS → SNI+Fingerprint+ALPN+Abaikan verifikasi; REALITY → SNI+Fingerprint+Public key+Short ID+SpiderX+mldsa65Verify; NONE → sembunyikan field keamanan. Header: back, judul `Edit Xray`, hapus (konfirmasi AlertDialog) + `Simpan`; `part="dasar"` menampilkan Dasar+Transport, `part="keamanan"` menampilkan Keamanan+Mux; simpan → `deps.profiles.upsert`.
- [ ] Semua teks UI bahasa Indonesia, tanpa helper/note/subtitle dekoratif; pakai `LapisTheme`/komponen. Test: unit test ViewModel/state (parser draft, conditional fields, simpan) dengan fake `LapisDeps`; `./gradlew :feature:main:testDebugUnitTest :feature:main:assembleDebug`; commit.

## Workstream D — Layar 08–14 (`:feature:session`)

**Files:** `feature/session/build.gradle.kts`, `feature/session/src/main/kotlin/id/lapis/vpn/feature/session/**`.

**Tasks:**
- [ ] `SessionNavGraph`: daftarkan `IMPOR_SSH, TERHUBUNG, LOG, PROFIL, PENGATURAN, PROXY_OPSI, UDPGW`.
- [ ] 08 Impor SSH: field Nama, Host, Port, Username, Password; selector "Mode SSH" (Direct/Payload/SNI/Proxy); field kondisional: Payload → editor payload; SNI → SNI/bug host + toggle "Verifikasi sertifikat" (default off); Proxy → payload + Proxy/Bug host (helper kecil "Port default 8080" hanya jika kosong); `Simpan` di header → validasi (nama/host/user/pass wajib; mode SNI wajib SNI; mode Proxy wajib proxy) → `deps.profiles.upsert` → `setActive` → `TERHUBUNG`/Beranda.
- [ ] 09 Terhubung: status dari `deps.connection.state` (Connecting/Connected/Failed/Disconnected), durasi & stats dari `deps.connection.stats`, preview 4 log terakhir, "Lihat log" → `LOG`, "Ganti profil" → `SERVER`, "Putuskan" → `disconnect()`. Saat butuh izin VPN (`needsVpnPermission`), tampilkan alur izin: ActivityResult `StartActivityForResult` dengan `Intent(VpnService.prepare)` lalu `onVpnPermissionResult(resultCode == RESULT_OK)`.
- [ ] 10 Log: daftar `deps.logs.entries` dalam `LapisTerminalPanel` (timestamp `HH:mm:ss.SSS`, level berwarna INFO/OK/WARN/ERROR, monospace), header `Salin` (clipboard), pill `Atur` pada baris WARN UDPGW → `UDPGW`; kosong → "Belum ada log sesi."
- [ ] 11 Profil: user card (Raka Pratama, raka@lapis.id, Paket Personal), daftar profil + aktif, baris Pengaturan → `PENGATURAN`.
- [ ] 12 Pengaturan: baris Proxy & Opsi Tunnel → `PROXY_OPSI`, UDPGW → `UDPGW`, toggle Sambung otomatis + Kill switch (auto-save via `deps.settings.update`).
- [ ] 13 Proxy & Opsi Tunnel: segmented HTTP/SOCKS5, field Proxy default (auto-save saat valid `host:port`/bug → normalize), toggle Kompresi data, SSH bits 0/1/2, Auto reconnect; header `Reset` → `resetTunnelDefaults()`; tanpa TLS/DNS.
- [ ] 14 UDPGW: toggle UDPGW, Host, Port, tombol `Salin` perintah `ProfileRules.UDPGW_COMMAND`; auto-save; status chip Aktif/Nonaktif.
- [ ] Test unit ViewModel/validasi (mode fields, proxy default 8080, settings update, log formatting) dengan fake `LapisDeps`; `./gradlew :feature:session:testDebugUnitTest :feature:session:assembleDebug`; commit.

## Workstream E — Engine bridge + VPN (`:core:engine`, `:core:vpn`)

**Files:** `core/engine/**`, `core/vpn/**`.

**Tasks:**
- [ ] `Engine` interface + `EngineProvider.create(context)`; `NativeEngine` via reflection ke `id.lapis.engine.LapisCore` bila AAR ada di classpath; `LoopbackEngine` fallback: buka `ServerSocket(0)` loopback SOCKS5 minimal (bisa CONNECT gagal dengan pesan "Engine native belum tersedia"), emit log INFO/OK/WARN realistis, stats dummy 0.
- [ ] `core/engine/build.gradle.kts`: `implementation(files("libs/lapis-core.aar"))` hanya jika file ada; AAR dari Workstream A.
- [ ] `LapisVpnService` (VpnService): `onStartCommand` start foreground (channel `lapis`, notifikasi dengan status + tombol Putuskan), `Builder` IPv4 `10.10.0.2/30` route `0.0.0.0/0`, IPv6 `fd00::2/126` route `::/0` (jika didukung), DNS `1.1.1.1`/`1.0.0.1`, `addDisallowedApplication(packageName)`, `setMetered(false)`, `setSession("Lapis")`, metadata `SUPPORTS_ALWAYS_ON`. Fail-closed: saat engine putus dengan kill switch aktif, TUN tetap berdiri sampai user disconnect.
- [ ] `VpnController : ConnectionManager`: state machine (`connect/toggle/disconnect/onVpnPermissionResult`), izin via `VpnService.prepare`; simpan state di `StateFlow`; statistik timer; auto-reconnect dengan backoff bila `settings.autoReconnect`; teruskan log engine ke `LogRepository` (redaksi password/UUID).
- [ ] TUN→SOCKS5: coba `hev-socks5-tunnel` via JNI (`core/vpn/src/main/jni`, `ndk-build` dengan NDK 27, ABI arm64-v8a + x86_64) dengan `Tun2Socks` interface; jika gagal di-build, sediakan `NoopTun2Socks` dan catat blocker di `core/vpn/README.md` — jangan klaim jalan.
- [ ] Test unit state machine (`VpnController` dengan fake service starter/engine) + `./gradlew :core:engine:assembleDebug :core:vpn:assembleDebug`; commit.

## Integrasi (main agent)

- [ ] `:app`: `MainActivity` (edge-to-edge, izin POST_NOTIFICATIONS Android 13+), `LapisApp` dengan `NavHost` + `LapisBottomNav` pada 5 route root, `AppContainer` (`LapisData`, `VpnController`, `LapisDeps`), manifest (INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE, POST_NOTIFICATIONS, CAMERA, `allowBackup=false`, `usesCleartextTraffic=false`).
- [ ] `./gradlew :app:assembleDebug` sukses; `./gradlew test` (semua unit test) sukses; cek `aapt2 dump badging`/APK ada.
- [ ] Smoke test emulator bila memungkinkan (`small_phone` AVD): install, launch, navigasi 5 tab, cek logcat crash; jika emulator tidak bisa dipakai, catat.
- [ ] Update `README.md` (cara build, status fitur, blocker jujur) dan `docs/superpowers/sdd/.../progress.md`.
