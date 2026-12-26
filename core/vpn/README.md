# `:core:vpn` — VPN service, state machine, dan tun2socks

## Status implementasi

| Bagian | Status |
|---|---|
| `LapisVpnService` foreground (`specialUse`, `BIND_VPN_SERVICE`) | Ada; manifest modul mendeklarasikan service, `SUPPORTS_ALWAYS_ON`, `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` |
| Notifikasi channel `lapis` + aksi **Putuskan** | Ada (`PendingIntent.getService` → `ACTION_STOP`, lalu `VpnRuntime.onStopRequested` memanggil `VpnController.disconnect`) |
| `VpnService.Builder` | IPv4 `10.10.0.2/30` + route `0.0.0.0/0`, IPv6 `fd00::2/126` + route `::/0` (try/catch), DNS `1.1.1.1`/`1.0.0.1`, `addDisallowedApplication(packageName)` (catch), `setMetered(false)`, `setSession("Lapis")`, `setBlocking(false)`, `establish()` |
| `VpnStateMachine` | State machine murni (tanpa Android Context), diuji JVM: izin VPN, connect/disconnect/toggle, stats timer 1 detik, auto-reconnect backoff 1/2/4/8/16/30 dtk, kill switch fail-closed, redaksi log |
| `VpnController(context, profiles, settings, logs)` | Meneruskan ke `VpnStateMachine` + `AndroidServiceStarter` + `EngineProvider` + `VpnService.prepare`; constructor tetap sesuai `AppContainer` |
| TUN → SOCKS5 | `HevTun2Socks` memanggil JNI `hev.htproxy.TProxyService` (`libhev-socks5-tunnel.so`), fallback `NoopTun2Socks` bila `.so` gagal dimuat |
| Log | Semua log lewat `LogRedactor` (password SSH, UUID, payload, `password=...`, link `vless://`/`vmess://`/`trojan://` disensor `***`) |

## Native hev-socks5-tunnel

- Sumber: `src/main/jni/hev-socks5-tunnel/` — salinan MIT `heiher/hev-socks5-tunnel` commit `c6e9857` beserta submodule `src/core`, `third-part/{lwip,yaml,hev-task-system}`.
- JNI: memakai `src/hev-jni.c` bawaan hev (mendaftarkan `TProxyStartService`, `TProxyStopService`, `TProxyIsRunning`, `TProxyGetStats` ke kelas Java `hev.htproxy.TProxyService` di `src/main/java/hev/htproxy/TProxyService.java`).
- Build: `src/main/jni/build-hev.sh` dengan NDK 27.3.13750724, `APP_ABI="arm64-v8a x86_64"`, `APP_PLATFORM=android-26`. Hasil `.so` sudah ada di `src/main/jniLibs/{arm64-v8a,x86_64}/libhev-socks5-tunnel.so` dan ikut dipaketkan AAR (terverifikasi lewat `unzip -l vpn-debug.aar`).
- Konfigurasi YAML ditulis ke `cacheDir/hev-socks5-tunnel.yml`:
  `tunnel ipv4 10.10.0.2 / ipv6 fd00::2`, `socks5 127.0.0.1:<socksPort>`, `udp: 'udp'`, `log-level: warn`.
- Bila `System.loadLibrary` / JNI gagal, `Tun2SocksProvider` memilih `NoopTun2Socks`: TUN tetap didirikan tetapi **paket tidak diteruskan** dan log WARN dicatat.

## Engine bridge (`:core:engine`)

- AAR Workstream A `core/engine/libs/lapis-core.aar` berisi `id.lapis.engine.LapisCore` (`Start(String profileJSON, String settingsJSON, int socksPort, Listener)`, `Stop()`, `Version()`) dan `id.lapis.engine.Listener.onLog(level, tag, message)`, plus `jni/arm64-v8a/libgojni.so`.
- `core/engine/build.gradle.kts` mengekstrak AAR menjadi `build/unpackedLapisCore/lapis-core-classes.jar` + `jniLibs/` saat build (AGP 8 menolak `implementation(files("*.aar"))` langsung di library module saat `bundleDebugAar`).
- `NativeEngine` memanggil API lewat refleksi; bila kelas tidak ada, `Start` melempar error, atau `.so` untuk ABI perangkat tidak ada (AAR saat ini hanya `arm64-v8a`), `NativeEngine` otomatis beralih ke `LoopbackEngine` (SOCKS5 loopback yang menolak CONNECT) dan mencatat WARN.
- `LoopbackEngine`: `ServerSocket(0)` di `127.0.0.1`, handshake SOCKS5 no-auth, semua CONNECT/UDP ASSOCIATE dibalas `0x01` general failure lalu socket ditutup, log realistis tanpa rahasia, `socksPort` terisi, `stop()` menutup socket dan `running=false`.

## Batasan jujur / belum diuji

- **Belum diuji di perangkat/emulator nyata.** Build dan unit test JVM lulus; `establish()`, foreground service, notifikasi, izin VPN, dan alur paket TUN→SOCKS5→engine belum diverifikasi end-to-end di Android.
- **Trafik TUN belum diverifikasi.** `libhev-socks5-tunnel.so` berhasil di-build untuk `arm64-v8a` + `x86_64` dan dipaketkan, tetapi belum ada tes yang membuktikan paket keluar-masuk TUN.
- **Statistik:** `durationSec` bertambah tiap detik; `totalBytes`/`downBps`/`upBps` hanya terisi bila engine mengimplementasikan `TrafficMeter`. `NativeEngine` dan `LoopbackEngine` saat ini melaporkan `0` byte (tidak mengarang angka); `HevTun2Socks.TProxyGetStats()` belum dihubungkan ke statistik sesi.
- **Kill switch fail-closed:** saat engine putus dan `settings.killSwitch=true`, `VpnStateMachine` tidak memanggil `serviceStarter.stop()`, TUN + foreground service tetap berdiri dan notifikasi diubah ke status kill switch sampai `disconnect()`. Paket selama TUN ditahan akan gagal/tertahan di tun2socks (tidak ada kebocoran), tetapi belum diuji di perangkat.
- **Auto-reconnect** berjalan dengan backoff selama pengguna belum disconnect; bila engine native putus diam-diam tanpa mengubah `Engine.running`, deteksi drop bergantung pada engine yang menandai `running=false` (Loopback/fake menandainya; `NativeEngine` belum punya sinyal status dari Go selain log).
- **ABI:** `libgojni.so` dari AAR hanya `arm64-v8a`; di `x86_64` engine native akan fallback ke loopback (hev tersedia untuk keduanya). `hev` JNI hanya untuk `arm64-v8a`/`x86_64`, bukan `armeabi-v7a`.
- **UDPGW, payload, SSH, Xray** sepenuhnya bergantung pada engine Go; modul ini hanya meneruskan JSON profil/settings ke `LapisCore.Start`.

## Verifikasi

```bash
export ANDROID_HOME=/home/jae/Android/Sdk ANDROID_SDK_ROOT=/home/jae/Android/Sdk
./gradlew :core:engine:testDebugUnitTest :core:engine:assembleDebug \
          :core:vpn:testDebugUnitTest :core:vpn:assembleDebug --console=plain
```

Hasil terakhir: `BUILD SUCCESSFUL`; `LoopbackEngineTest` 3/3 lulus, `VpnStateMachineTest` 12/12 lulus.
