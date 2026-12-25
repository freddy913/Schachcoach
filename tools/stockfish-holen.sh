#!/usr/bin/env bash
# Laedt das offizielle Stockfish 19 (Android ARMv8, universal) und legt es als libstockfish.so ab.
# Mit "--rechner" zusaetzlich die Linux-Version fuer die Unit-Tests nach toolchain/.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd); T=$(mktemp -d)
B=https://github.com/official-stockfish/Stockfish/releases/download/sf_19
ZIEL="$ROOT/app/src/main/jniLibs/arm64-v8a"; mkdir -p "$ZIEL"
curl -fsSL "$B/stockfish-android-arm64-universal.tar.gz" | tar xz -C "$T"
echo "ffd8fc2004d3d19f9fdab95d84c92709aea92e8d3af405eda0b281b23cf1daf8  $T/stockfish/stockfish-android-arm64-universal" | sha256sum -c -
cp "$T/stockfish/stockfish-android-arm64-universal" "$ZIEL/libstockfish.so"
if [ "${1:-}" = "--rechner" ]; then
  mkdir -p "$ROOT/toolchain"
  curl -fsSL "$B/stockfish-linux-x86-64-universal.tar.gz" | tar xz -C "$ROOT/toolchain"
  echo "STOCKFISH=$ROOT/toolchain/stockfish/stockfish-linux-x86-64-universal"
fi
rm -rf "$T"
