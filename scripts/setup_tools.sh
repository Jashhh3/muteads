#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(dirname "$SCRIPT_DIR")"
TOOLS_DIR="$REPO_ROOT/.tools"
DL_DIR="$TOOLS_DIR/downloads"
mkdir -p "$TOOLS_DIR" "$DL_DIR"

OS="$(uname -s)"
ARCH="$(uname -m)"

# 1. Android platform-tools (adb)
if [[ ! -x "$TOOLS_DIR/platform-tools/adb" ]]; then
  echo "[1/4] Downloading Android platform-tools (adb)..."
  if [[ "$OS" == "Darwin" ]]; then
    URL="https://dl.google.com/android/repository/platform-tools-latest-darwin.zip"
  else
    URL="https://dl.google.com/android/repository/platform-tools-latest-linux.zip"
  fi
  curl -f -sSL "$URL" -o "$DL_DIR/platform-tools.zip"
  unzip -q -o "$DL_DIR/platform-tools.zip" -d "$TOOLS_DIR"
  rm -f "$DL_DIR/platform-tools.zip"
else
  echo "[1/4] adb already present."
fi

# 2. Astral uv
if ! command -v uv >/dev/null 2>&1 && [[ ! -x "$TOOLS_DIR/uv/uv" ]]; then
  echo "[2/4] Installing Astral uv..."
  curl -LsSf https://astral.sh/uv/install.sh | env UV_UNMANAGED_INSTALL="$TOOLS_DIR/uv" sh
else
  echo "[2/4] uv already present."
fi
UV_BIN="$(command -v uv || echo "$TOOLS_DIR/uv/uv")"

# 3. OpenJDK 17 & Android build-tools (if not installed)
if [[ ! -d "$TOOLS_DIR/build-tools" ]]; then
  echo "[3/4] Downloading Android build-tools 34 & platform 34..."
  if [[ "$OS" == "Darwin" ]]; then
    BT_URL="https://dl.google.com/android/repository/build-tools_r34-macosx.zip"
    JDK_OS="mac"
  else
    BT_URL="https://dl.google.com/android/repository/build-tools_r34-linux.zip"
    JDK_OS="linux"
  fi
  JDK_ARCH="x64"
  [[ "$ARCH" == "arm64" || "$ARCH" == "aarch64" ]] && JDK_ARCH="aarch64"

  curl -f -sSL "$BT_URL" -o "$DL_DIR/build-tools.zip"
  curl -f -sSL "https://dl.google.com/android/repository/platform-34-ext7_r03.zip" -o "$DL_DIR/platform-34.zip"
  mkdir -p "$TOOLS_DIR/build-tools" "$TOOLS_DIR/platforms"
  unzip -q -o "$DL_DIR/build-tools.zip" -d "$TOOLS_DIR/build-tools"
  unzip -q -o "$DL_DIR/platform-34.zip" -d "$TOOLS_DIR/platforms"
  rm -f "$DL_DIR/build-tools.zip" "$DL_DIR/platform-34.zip"

  if ! command -v javac >/dev/null 2>&1; then
    curl -f -sSL "https://api.adoptium.net/v3/binary/latest/17/ga/$JDK_OS/$JDK_ARCH/jdk/hotspot/normal/eclipse" -o "$DL_DIR/jdk17.tar.gz"
    mkdir -p "$TOOLS_DIR/jdk17"
    tar -xzf "$DL_DIR/jdk17.tar.gz" -C "$TOOLS_DIR/jdk17"
    rm -f "$DL_DIR/jdk17.tar.gz"
  fi
fi

# 4. ARTEMIS
ARTEMIS_DIR="$REPO_ROOT/artemis"
if [[ ! -d "$ARTEMIS_DIR" ]]; then
  echo "[4/4] Cloning ARTEMIS into $ARTEMIS_DIR..."
  git clone https://github.com/google/artemis.git "$ARTEMIS_DIR"
fi
if [[ ! -f "$ARTEMIS_DIR/.env" && -f "$ARTEMIS_DIR/.env.example" ]]; then
  cp "$ARTEMIS_DIR/.env.example" "$ARTEMIS_DIR/.env"
fi
echo "[4/4] Syncing ARTEMIS dependencies..."
(cd "$ARTEMIS_DIR" && PATH="$TOOLS_DIR/platform-tools:$TOOLS_DIR/uv:$PATH" "$UV_BIN" sync --quiet)

# 5. Current d8/R8. The d8 bundled with build-tools 34 (R8 8.2.2) crashes with an
# internal NPE on this codebase, so compile dex with a maintained R8 release.
R8_JAR="$TOOLS_DIR/r8.jar"
R8_VERSION="8.9.35"
if [[ ! -f "$R8_JAR" ]]; then
  echo "[build] Downloading R8 $R8_VERSION (d8)..."
  curl -f -sSL "https://storage.googleapis.com/r8-releases/raw/$R8_VERSION/r8.jar" -o "$R8_JAR"
fi

rm -rf "$DL_DIR"
echo "[OK] Workspace tools ready in $TOOLS_DIR"
