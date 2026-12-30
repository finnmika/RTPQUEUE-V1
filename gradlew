#!/usr/bin/env sh
# RTPQUEUE Gradle launcher. Uses a system Gradle if available; otherwise bootstraps Gradle 9.2.1.
set -eu
GRADLE_VERSION="9.2.1"
if command -v gradle >/dev/null 2>&1; then
  exec gradle "$@"
fi
WRAPPER_DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)/.gradle-bootstrap"
GRADLE_HOME="$WRAPPER_DIR/gradle-$GRADLE_VERSION"
GRADLE_BIN="$GRADLE_HOME/bin/gradle"
if [ ! -x "$GRADLE_BIN" ]; then
  mkdir -p "$WRAPPER_DIR"
  ARCHIVE="$WRAPPER_DIR/gradle-$GRADLE_VERSION-bin.zip"
  if command -v curl >/dev/null 2>&1; then
    curl -fL --retry 3 "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" -o "$ARCHIVE"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$ARCHIVE" "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
  else
    echo "Gradle bootstrap needs curl or wget." >&2
    exit 1
  fi
  if command -v unzip >/dev/null 2>&1; then
    unzip -q -o "$ARCHIVE" -d "$WRAPPER_DIR"
  else
    echo "Gradle bootstrap needs unzip." >&2
    exit 1
  fi
  rm -f "$ARCHIVE"
fi
exec "$GRADLE_BIN" "$@"
