#!/usr/bin/env bash
# Build ulang libhev-socks5-tunnel.so untuk arm64-v8a + x86_64 memakai NDK 27.
# Sumber hev-socks5-tunnel (MIT) ada di core/vpn/src/main/jni/hev-socks5-tunnel.
set -euo pipefail
NDK="${ANDROID_NDK_HOME:-/home/jae/Android/Sdk/ndk/27.3.13750724}"
HERE="$(cd "$(dirname "$0")" && pwd)"
SRC="$HERE/hev-socks5-tunnel"
OUT="$HERE/../jniLibs"

cd "$SRC"
"$NDK/ndk-build" \
  NDK_PROJECT_PATH=. \
  APP_BUILD_SCRIPT=./Android.mk \
  NDK_APPLICATION_MK=./Application.mk \
  APP_ABI="arm64-v8a x86_64" \
  APP_PLATFORM=android-26 \
  -j4

mkdir -p "$OUT/arm64-v8a" "$OUT/x86_64"
cp libs/arm64-v8a/libhev-socks5-tunnel.so "$OUT/arm64-v8a/"
cp libs/x86_64/libhev-socks5-tunnel.so "$OUT/x86_64/"
rm -rf obj libs
echo "OK: libhev-socks5-tunnel.so disalin ke $OUT"
