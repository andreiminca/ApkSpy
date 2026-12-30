#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
STUDIO_LIB="$ROOT_DIR/lib"

if [ ! -f "$STUDIO_LIB/jadx-gui-dev.jar" ]; then
  STUDIO_LIB="$ROOT_DIR/upstream/jadx/jadx-gui/build/install/jadx-gui/lib"
fi

if [ ! -f "$STUDIO_LIB/jadx-gui-dev.jar" ]; then
  echo "[ApkSpy] Building :jadx-gui:installDist..."
  (cd "$ROOT_DIR/upstream/jadx" && ./gradlew :jadx-gui:installDist)
fi

JAVA_BIN="java"
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
  JAVA_BIN="$JAVA_HOME/bin/java"
fi

exec "$JAVA_BIN" \
  -Xms128M -XX:MaxRAMPercentage=70.0 \
  --add-opens=java.base/java.lang=ALL-UNNAMED \
  --enable-native-access=ALL-UNNAMED \
  -cp "$STUDIO_LIB/*" \
  jadx.gui.JadxGUI "$@"
