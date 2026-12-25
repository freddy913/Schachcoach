#!/usr/bin/env bash
# Baut core (und optional vision) ohne Gradle/Maven und fuehrt die JUnit-Tests aus.
# Aufruf: tools/offline-test.sh core|vision [Testklassen-Filter-Regex]
set -euo pipefail
MOD=${1:?core|vision}; FILTER=${2:-.}
ROOT=$(cd "$(dirname "$0")/.." && pwd); TC=${TOOLCHAIN:-/home/claude/toolchain}; L=$TC/lib
OUT=${OUTDIR:-/tmp/schachbuild}/$MOD; rm -rf "$OUT"; mkdir -p "$OUT/main" "$OUT/test"
CP=$(ls $L/*.jar | tr '\n' ':')
export JAVA_OPTS="-Xmx1500m"
$TC/kotlinc/bin/kotlinc -nowarn -no-stdlib -no-reflect -jvm-target 17 -cp "$CP" -d "$OUT/main" "$ROOT/$MOD/src/main/kotlin" 2>&1 | grep -vE 'Picked up' || true
[ -n "$(find "$OUT/main" -name '*.class' -print -quit)" ] || { echo "KOMPILIEREN FEHLGESCHLAGEN (main)"; exit 1; }
$TC/kotlinc/bin/kotlinc -nowarn -no-stdlib -no-reflect -jvm-target 17 -Xfriend-paths="$OUT/main" -cp "$OUT/main:$CP" -d "$OUT/test" "$ROOT/$MOD/src/test/kotlin" 2>&1 | grep -vE 'Picked up' || true
CLS=$(cd "$OUT/test" && find . -name '*Test.class' | sed 's#^\./##;s#/#.#g;s#\.class$##' | grep -E "$FILTER" || true)
[ -n "$CLS" ] || { echo "KEINE TESTS / TESTS KOMPILIEREN NICHT"; exit 1; }
cd "$ROOT/$MOD"
STOCKFISH=${STOCKFISH:-$TC/sfx/stockfish/stockfish-linux-x86-64-universal} java -Xmx1500m -Djava.library.path=/usr/lib/jni -cp "$OUT/main:$OUT/test:$CP:src/main/resources:src/test/resources" org.junit.runner.JUnitCore $CLS 2>&1 | grep -v 'Picked up'
