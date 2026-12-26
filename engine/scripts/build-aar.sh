#!/usr/bin/env bash
# Build AAR engine Lapis untuk Android arm64 lalu suntikkan shim LapisCore.
# Pemakaian: bash scripts/build-aar.sh   (dari direktori engine/)
set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
export GOTOOLCHAIN="${GOTOOLCHAIN:-auto}"
export GOMAXPROCS="${GOMAXPROCS:-2}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/27.3.13750724}"
JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk}"

ENGINE_DIR="$(cd "$(dirname "$0")/.." && pwd)"
OUT_DIR="$ENGINE_DIR/../core/engine/libs"
OUT_AAR="$OUT_DIR/lapis-core.aar"
mkdir -p "$OUT_DIR"

cd "$ENGINE_DIR"
rm -f "$OUT_AAR" "$OUT_DIR/lapis-core-sources.jar"

gomobile bind -v -javapkg=id.lapis -target=android/arm64 -androidapi 26 -trimpath -o "$OUT_AAR" ./mobile
rm -f "$OUT_DIR/lapis-core-sources.jar"

# Suntikkan kelas shim id.lapis.engine.LapisCore ke classes.jar di dalam AAR.
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
cd "$TMP"
unzip -q "$OUT_AAR" classes.jar
mkdir -p classes_out
"$JAVA_HOME/bin/javac" --release 8 -cp classes.jar -d classes_out \
    "$ENGINE_DIR/mobile/javashim/id/lapis/engine/LapisCore.java"
"$JAVA_HOME/bin/jar" uf classes.jar -C classes_out id/lapis/engine/LapisCore.class
python3 - "$OUT_AAR" "$TMP/classes.jar" <<'PY'
import os, sys, zipfile
aar, classes = sys.argv[1], sys.argv[2]
tmp = aar + ".new"
with zipfile.ZipFile(aar) as zin, zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as zout:
    names = set()
    for info in zin.infolist():
        names.add(info.filename)
        data = zin.read(info.filename)
        if info.filename == "classes.jar":
            with open(classes, "rb") as fh:
                data = fh.read()
        zout.writestr(info, data)
    if "classes.jar" not in names:
        zout.write(classes, "classes.jar")
os.replace(tmp, aar)
PY

echo "AAR siap: $OUT_AAR"
