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
rm -rf "$BUILD_DIR"
OBJ_DIR="$BUILD_DIR/obj"
DEX_DIR="$BUILD_DIR/dex"
GEN_DIR="$BUILD_DIR/gen"
mkdir -p "$OBJ_DIR" "$DEX_DIR" "$GEN_DIR" "$(dirname "$OUT_APK")"

MANIFEST="$SCRIPT_DIR/AndroidManifest.xml"
RES_DIR="$SCRIPT_DIR/res"
RES_ZIP="$BUILD_DIR/res.zip"
UNSIGNED_APK="$BUILD_DIR/unsigned.apk"
ALIGNED_APK="$BUILD_DIR/aligned.apk"

echo "[1/6] Compiling resources with aapt2..."
"$BT_DIR/aapt2" compile --dir "$RES_DIR" -o "$RES_ZIP"

echo "[2/6] Linking manifest and resources with aapt2..."
"$BT_DIR/aapt2" link -o "$UNSIGNED_APK" --manifest "$MANIFEST" -I "$ANDROID_JAR" --java "$GEN_DIR" --auto-add-overlay "$RES_ZIP"

echo "[3/6] Compiling Java sources..."
mapfile -t JAVA_FILES < <(find "$SCRIPT_DIR/src" "$GEN_DIR" -name "*.java" -type f)
"$JDK_BIN/javac" -encoding UTF-8 --release 11 -classpath "$ANDROID_JAR" -d "$OBJ_DIR" "${JAVA_FILES[@]}"

echo "[4/6] Converting bytecode to DEX with d8..."
mapfile -t CLASS_FILES < <(find "$OBJ_DIR" -name "*.class" -type f)
# build-tools 34 ships R8 8.2.2, which fails with an internal NPE on this codebase.
# scripts/setup_tools.sh downloads a current R8; use it when available.
D8_CMD=("$BT_DIR/d8")
if [[ -f "$TOOLS_DIR/r8.jar" ]]; then
  D8_CMD=("$JDK_BIN/java" -cp "$TOOLS_DIR/r8.jar" com.android.tools.r8.D8)
fi
"${D8_CMD[@]}" --min-api 29 --lib "$ANDROID_JAR" --output "$DEX_DIR" "${CLASS_FILES[@]}"

echo "[5/6] Adding classes.dex and aligning APK..."
cp "$DEX_DIR/classes.dex" "$BUILD_DIR/classes.dex"
(cd "$BUILD_DIR" && "$JDK_BIN/jar" uf "$UNSIGNED_APK" "classes.dex")
"$BT_DIR/zipalign" -f -p 4 "$UNSIGNED_APK" "$ALIGNED_APK"

echo "[6/6] Signing APK with local debug keystore..."
KEYSTORE="$TOOLS_DIR/debug.keystore"
if [[ ! -f "$KEYSTORE" ]]; then
  "$JDK_BIN/keytool" -genkeypair -v -keystore "$KEYSTORE" -storepass android -alias muteads \
    -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=MuteAds,OU=OpenSource,O=MuteAds,L=Local,S=Local,C=US" >/dev/null 2>&1
fi
"$BT_DIR/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android --out "$OUT_APK" "$ALIGNED_APK"

echo "[OK] Built signed APK: $OUT_APK"
