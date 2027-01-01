#!/usr/bin/env bash
set -euo pipefail
java -jar target/*-benchmarks.jar \
  '.*(InterpreterBenchmark\.(compileNumeric|executeNumeric|uncachedGlyphs|renderSvg|renderRaster)|WarmPngBenchmark\.convert)$' \
  -p iterations=1000 -p document=raster-operators.eps,ruler.eps \
  -f 1 -t 1 -wi 4 -w 500ms -i 5 -r 400ms -foe true -prof gc \
  -jvmArgs '-Xms384m -Xmx384m -XX:ActiveProcessorCount=1 -Djava.awt.headless=true -Dpostscript.pngProfile=FAST' \
  -rf json -rff "$1"
