#!/usr/bin/env bash
# Run from the parent of the two checkouts. Build each side just once.
set -euo pipefail
out="$PWD/results"
mkdir -p "$out"
{
  java -version 2>&1
  lscpu
  for side in base head; do git -C "$side" rev-parse HEAD; done
  sha256sum head/corpus/raster-operators.eps head/fiji/ruler.eps
} > "$out/environment.txt"
rm -rf base/src/jmh
cp -R head/src/jmh base/src/
for side in base head; do
  (cd "$side" && mvn -B -ntp -Pbenchmarks -DskipTests clean package)
  mkdir -p "$side/target/corpus"
  cp head/corpus/raster-operators.eps head/fiji/ruler.eps "$side/target/corpus/"
done
# Counterbalance the order of the four adjacent pairs.
for pair in 1 2 3 4; do
  order=(base head)
  if ((pair == 2 || pair == 3)); then order=(head base); fi
  for side in "${order[@]}"; do
    (cd "$side" && bash ../head/benchmarks/performance/fork.sh "$out/$side-$pair.json")
  done
done
python3 head/benchmarks/performance/report.py "$out" "$(git -C base rev-parse HEAD)" "$(git -C head rev-parse HEAD)"
