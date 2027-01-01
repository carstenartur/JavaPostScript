#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
classes=${JPS_CLASSES:-"$here/../../target/classes"}
deps=${JPS_CORE_CP:-"$here/../../target/core.cp"}
if [[ ! -f "$classes/io/github/carstenartur/postscript/DebugSession.class" || ! -s "$deps" ]]; then
    echo 'Build the interpreter first with mvn -B compile.' >&2
    exit 1
fi

callbacks=false
case "${1:-}" in
    --callbacks) nested=false; callbacks=true ;;
    --nested) nested=true ;;
    '') nested=false ;;
    *) echo "Usage: $0 [--nested|--callbacks]" >&2; exit 2 ;;
esac
out=$(mktemp -d "${TMPDIR:-/tmp}/jps-warm-debug.XXXXXXXX")
echo "Results in $out"
cp="$classes:$(cat "$deps")"
flags=(-Djps.callbacks="$callbacks" -Djps.nested="$nested" -Djava.awt.headless=true -Xms384m -Xmx384m -XX:ActiveProcessorCount=2)
{
    java -version
    javac -version
    echo "VM options ${flags[*]}"
    echo "Classpath $cp"
} >"$out/environment.txt" 2>&1
javac --release 25 -proc:none -Xlint:all -Werror -cp "$cp" -d "$out" "$here/WarmDebug.java"
echo 'fork,pair,first,traversals,replay_ms,session_ms,replay_over_session' >"$out/pairs.csv"
for fork in 1 2 3; do
    echo "Running JVM $fork"
    # HotSpot can also print startup diagnostics on stdout.
    java "${flags[@]}" -cp "$out:$cp" WarmDebug "$fork" >>"$out/jvm-output.txt" 2>>"$out/validation.log" ||
        { cat "$out/validation.log" >&2; exit 1; }
done
awk '/^[0-9]+,-?[0-9]+,/ { print; next } { print > "/dev/stderr" }' "$out/jvm-output.txt" >>"$out/pairs.csv"
cat "$out/validation.log"
python3 - "$out/pairs.csv" <<'PY' | tee "$out/summary.txt"
import csv
import statistics
import sys

with open(sys.argv[1], newline="", encoding="utf-8") as source:
    samples = list(csv.DictReader(source))
expected = {(f, p) for f in range(1, 4) for p in range(-10, 12)}
if len(samples) != len(expected) or {(int(r["fork"]), int(r["pair"])) for r in samples} != expected:
    raise SystemExit("Incomplete or duplicated measurement pairs")
rows = [r for r in samples if int(r["pair"]) >= 0]
for fork in ["1", "2", "3", "all"]:
    batch = [r for r in rows if fork == "all" or r["fork"] == fork]
    faster = sum(float(r["replay_over_session"]) > 1 for r in batch)
    print(f"JVM {fork}, session faster in {faster}/{len(batch)} measured pairs")
    for field in ("replay_ms", "session_ms", "replay_over_session"):
        values = [float(r[field]) for r in batch]
        q1, median, q3 = statistics.quantiles(values, n=4, method="exclusive")
        print(f"  {field} median {median:.6f}, Q1 {q1:.6f}, Q3 {q3:.6f}, "
              f"range {min(values):.6f} to {max(values):.6f}")
PY
