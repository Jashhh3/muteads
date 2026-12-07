#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(dirname "$SCRIPT_DIR")"
TOOLS_DIR="$REPO_ROOT/.tools"
OUT_APK="${1:-$SCRIPT_DIR/dist/muteads.apk}"

JAVAC_BIN="$(command -v javac || find "$TOOLS_DIR/jdk17" -name javac -type f | head -n1)"
JDK_BIN="$(dirname "$JAVAC_BIN")"
AAPT2_BIN="$(find "$TOOLS_DIR/build-tools" -name aapt2 -type f | head -n1)"
BT_DIR="$(dirname "$AAPT2_BIN")"
ANDROID_JAR="$(find "$TOOLS_DIR/platforms" -name android.jar -type f | head -n1)"

if [[ -z "$JDK_BIN" || -z "$BT_DIR" || -z "$ANDROID_JAR" ]]; then
  echo "Missing toolchain in $TOOLS_DIR. Run scripts/setup_tools.sh first." >&2
  exit 1
fi

export JAVA_HOME="$(dirname "$JDK_BIN")"
export PATH="$JDK_BIN:$PATH"

BUILD_DIR="$SCRIPT_DIR/build"
OBJ_DIR="$BUILD_DIR/obj"
DEX_DIR="$BUILD_DIR/dex"
mkdir -p "$OBJ_DIR" "$DEX_DIR" "$(dirname "$OUT_APK")"

MANIFEST="$SCRIPT_DIR/AndroidManifest.xml"
UNSIGNED_APK="$BUILD_DIR/unsigned.apk"
ALIGNED_APK="$BUILD_DIR/aligned.apk"

echo "[1/5] Packaging manifest with aapt2..."
"$BT_DIR/aapt2" link -o "$UNSIGNED_APK" --manifest "$MANIFEST" -I "$ANDROID_JAR" --auto-add-overlay

echo "[2/5] Compiling Java sources..."
mapfile -t JAVA_FILES < <(find "$SCRIPT_DIR/src" -name "*.java" -type f)
"$JDK_BIN/javac" -source 11 -target 11 -classpath "$ANDROID_JAR" -d "$OBJ_DIR" "${JAVA_FILES[@]}"

echo "[3/5] Converting bytecode to DEX with d8..."
mapfile -t CLASS_FILES < <(find "$OBJ_DIR" -name "*.class" -type f)
"$BT_DIR/d8" --min-api 29 --lib "$ANDROID_JAR" --output "$DEX_DIR" "${CLASS_FILES[@]}"

echo "[4/5] Adding classes.dex and aligning APK..."
cp "$DEX_DIR/classes.dex" "$BUILD_DIR/classes.dex"
(cd "$BUILD_DIR" && "$JDK_BIN/jar" uf "$UNSIGNED_APK" "classes.dex")
"$BT_DIR/zipalign" -f -p 4 "$UNSIGNED_APK" "$ALIGNED_APK"

echo "[5/5] Signing APK with local debug keystore..."
KEYSTORE="$TOOLS_DIR/debug.keystore"
if [[ ! -f "$KEYSTORE" ]]; then
  "$JDK_BIN/keytool" -genkeypair -v -keystore "$KEYSTORE" -storepass android -alias muteads \
    -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=MuteAds,OU=OpenSource,O=MuteAds,L=Local,S=Local,C=US" >/dev/null 2>&1
fi
"$BT_DIR/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android --out "$OUT_APK" "$ALIGNED_APK"

echo "[OK] Built signed APK: $OUT_APK"
