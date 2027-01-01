#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
set -euo pipefail
cd "$(dirname "$0")/../.."
d=examples/debugger
cp="target/classes:$(cat target/core.cp)"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
javac --release 25 -g -Xlint:all -Werror -proc:none -cp "$cp" -d "$work" "$d/src/main/java/example/DebugConsole.java"
# Preserve the CRLF offsets used by files opened on Windows.
sed 's/$/\r/' "$d/sample.ps" >"$work/sample.ps"
java -Djava.awt.headless=true -cp "$work:$cp" example.DebugConsole "$work/sample.ps" >"$work/transcript" <<'INPUT'
list
next
break 4:6
continue
over
back
out
inspect
restart
clear
watch write side
continue
inspect
watch off
level 1
continue
level 2
continue
level 3
continue
level compat
break 4
continue
next
next
quit
INPUT
cat "$work/transcript"
for phrase in 'at 4:6 next square' 'at 2:11 next dup' 'at 2:15 next mul' 'integertype 144' \
        'Change Event[kind=write, name=side' 'Failure undefined: rectfill' \
        'next <end> [LEVEL_2' 'next <end> [LEVEL_3' 'at 4:1 next side [COMPATIBILITY'; do
    grep -Fq "$phrase" "$work/transcript" || { echo "Missing $phrase" >&2; exit 1; }
done
test "$(grep -c 'at 5:1 next /area' "$work/transcript")" -eq 2
test "$(grep -c '^Failure ' "$work/transcript")" -eq 1
echo 'PostScript debugger console smoke test passed'
