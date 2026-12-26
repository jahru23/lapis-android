# JNI tun2socks (hev-socks5-tunnel, MIT)

- `hev-socks5-tunnel/` — salinan sumber hev-socks5-tunnel (commit `c6e9857`) beserta submodule `src/core`, `third-part/{lwip,yaml,hev-task-system}`.
- `hev-socks5-tunnel/src/hev-jni.c` — wrapper JNI bawaan hev; mendaftarkan 4 native method ke kelas Java `hev.htproxy.TProxyService` (`core/vpn/src/main/java/hev/htproxy/TProxyService.java`).
- `build-hev.sh` — build ulang dengan NDK 27 (`APP_ABI="arm64-v8a x86_64" APP_PLATFORM=android-26`).
- Hasil build ada di `core/vpn/src/main/jniLibs/{arm64-v8a,x86_64}/libhev-socks5-tunnel.so` dan dipaketkan Gradle sebagai jniLibs.

Kotlin: `id.lapis.vpn.vpn.HevTun2Socks` memanggil `TProxyService.TProxyStartService(configPath, fd)`
dengan konfigurasi YAML di cacheDir (SOCKS5 `127.0.0.1:<socksPort>`).
