#!/usr/bin/env bash
# Smoke test emulator: install, launch, cek proses + foreground + teks UI + tidak ada crash.
# Dipanggil dari GitHub Actions (reactivecircus/android-emulator-runner).
set -uo pipefail

APK="${1:-apk/app-debug.apk}"

adb install -r "$APK" || exit 1
adb shell pm grant id.lapis.vpn android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb logcat -c
adb shell am start -W -n id.lapis.vpn/.app.MainActivity || exit 1
sleep 10

adb exec-out screencap -p > lapis-beranda.png
# Dump UI dengan retry: dialog sistem (izin VPN/notifikasi) bisa muncul sesaat
# menimpa Beranda — tutup dengan BACK lalu coba lagi, jangan gagal karena timing.
: > ui.xml
for i in 1 2 3 4 5 6; do
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb shell cat /sdcard/ui.xml > ui.xml 2>/dev/null || true
  if grep -q 'text="Belum terhubung"' ui.xml; then
    break
  fi
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 3
done
adb exec-out screencap -p > lapis-beranda.png
adb logcat -d > logcat.txt 2>&1
adb shell "ps -A | grep id.lapis.vpn" > ps.txt 2>&1
adb shell "dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'" > focus.txt 2>&1

echo "--- ps ---"
cat ps.txt
echo "--- focus ---"
cat focus.txt

if ! grep -q "id.lapis.vpn" ps.txt; then
  echo "APP PROCESS NOT FOUND"
  adb shell dumpsys activity exit-info id.lapis.vpn > exit-info.txt 2>&1 || true
  cat exit-info.txt
  adb logcat -d -s AndroidRuntime:E | tail -120
  exit 1
fi

if ! grep -q "id.lapis.vpn" focus.txt; then
  echo "APP NOT IN FOREGROUND"
  exit 1
fi

if grep -q "FATAL EXCEPTION" logcat.txt; then
  grep -A 40 "FATAL EXCEPTION" logcat.txt | head -120
  exit 1
fi

if ! grep -q 'text="Belum terhubung"' ui.xml; then
  echo "HOME UI TEXT NOT FOUND"
  head -c 2000 ui.xml
  exit 1
fi

echo "SMOKE OK"
