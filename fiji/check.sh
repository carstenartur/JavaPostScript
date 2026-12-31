#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
set -euo pipefail
app=$(realpath "$1")
python3 fiji/site.py "$app" "$2"
site=$(realpath "$2")
fixture=$PWD/java-postscript-imageio/integration
cp fiji/{measure.ijm,ruler.eps} "$fixture/pages.ps" "$site/"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/home"
cp="$tmp:$app/jars/*:$app/jars/linux64/*:$app/plugins/*"
javac -proc:none -cp "$cp" -d "$tmp" fiji/Check*.java "$fixture"/{MenuTest,FijiTest}.java
scripts="$PWD/fiji"
cd "$app"
java -cp plugins/JavaPostScript_ImageIO.jar jpsfiji.postscript.imageio.RenderWorker 144 2 < "$site/pages.ps" |
    java -cp "$cp" jpsfiji.postscript.imageio.CheckPacket
if [[ ${3:-} == --docker ]]; then
    docker pull "$(java -cp "$cp" CheckIsolation)"
    java -cp "$cp" CheckIsolation "$site/pages.ps"
fi
run_test() {
    timeout 100 java --add-opens=java.base/java.lang=ALL-UNNAMED --add-opens=java.base/java.util=ALL-UNNAMED \
      -Duser.home="$tmp/home" -Dij.dir="$app" -Dplugins.dir="$app" -Dimagej.dir="$app" \
      -cp "$cp" "$@"
}
run_test CheckMeasurement "$site/measure.ijm" "$site/ruler.eps"
run_test FijiTest "$site/pages.ps"
java -cp plugins/JavaPostScript_ImageIO.jar jpsfiji.postscript.imageio.RenderWorker 144 1 < "$site/ruler.eps" |
    java -cp "$cp" jpsfiji.postscript.imageio.CheckPreview "$site/ruler.png"
python3 "$scripts/landing.py" "$site"
python3 "$scripts/check_page.py" "$site"
