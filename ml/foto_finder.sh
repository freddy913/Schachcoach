#!/usr/bin/env bash
# Baut vision + FotoMessen und laesst den Brettfinder ueber eine Aufteilung laufen.
# Aufruf: ml/foto_finder.sh train|val|test   -> $FOTO/arbeit/finder_<teil>.csv
set -euo pipefail
TEIL=${1:?train|val|test}
ROOT=$(cd "$(dirname "$0")/.." && pwd); TC=${TOOLCHAIN:-/home/claude/toolchain}; L=$TC/lib
FOTO=${FOTO:-/home/claude/foto}; OUT=${OUTDIR:-/tmp/bauG}/finder-$TEIL; rm -rf "$OUT"; mkdir -p "$OUT"
CP=$(ls $L/*.jar | tr '\n' ':')
JAVA_OPTS="-Xmx700m" $TC/kotlinc/bin/kotlinc -nowarn -no-stdlib -no-reflect -jvm-target 17 -cp "$CP" -d "$OUT" \
  "$ROOT/vision/src/main/kotlin" "$ROOT/ml/kotlin/FotoMessen.kt" 2>&1 | grep -v 'Picked up' || true
python3 "$ROOT/ml/foto_messen.py" liste "$TEIL" > "$OUT/liste.txt"
java -Xmx700m -Djava.library.path=/usr/lib/jni -cp "$OUT:$CP" FotoMessenKt "$FOTO/klein" "$OUT/liste.txt" "$FOTO/arbeit/finder_$TEIL.csv" 2>&1 | grep -v 'Picked up' || true
python3 "$ROOT/ml/foto_messen.py" finder "$TEIL"
