#!/usr/bin/env bash
# Nach "foto_messen.py modell <teil> <tflite>": Ausrichtung/FEN mit der Kotlin-Logik. Aufruf: foto_kette.sh val|test
set -euo pipefail
TEIL=${1:?val|test}
ROOT=$(cd "$(dirname "$0")/.." && pwd); TC=${TOOLCHAIN:-/home/claude/toolchain}
FOTO=${FOTO:-/home/claude/foto}; OUT=${OUTDIR:-/tmp/bauG}/kette; rm -rf "$OUT"; mkdir -p "$OUT"
CP=$(ls $TC/lib/*.jar | tr '\n' ':')
JAVA_OPTS="-Xmx700m" $TC/kotlinc/bin/kotlinc -nowarn -no-stdlib -no-reflect -jvm-target 17 -cp "$CP" -d "$OUT" \
  "$ROOT/vision/src/main/kotlin" "$ROOT/ml/kotlin/FotoKette.kt" 2>&1 | grep -v 'Picked up' || true
A=$FOTO/arbeit
java -Xmx700m -Djava.library.path=/usr/lib/jni -cp "$OUT:$CP" FotoKetteKt "$FOTO/klein" "$A/kette_$TEIL.txt" "$A/kette_$TEIL.f32" "$A/kette_$TEIL.out" 2>&1 | grep -v 'Picked up' || true
python3 "$ROOT/ml/foto_messen.py" ende "$TEIL"
