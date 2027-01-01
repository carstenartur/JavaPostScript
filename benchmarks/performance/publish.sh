#!/usr/bin/env bash
# Publish only generated summaries to a data-only branch, never overwrite main.
set -euo pipefail
ref=refs/heads/performance-data
if [[ $(git ls-remote origin refs/heads/main | cut -f1) != "$GITHUB_SHA" ]]; then
  echo "A newer main revision has superseded this run."
  exit 0
fi
parent=()
if [[ -n $(git ls-remote origin "$ref") ]]; then
  git fetch --depth=1 origin "$ref"
  parent=(-p "$(git rev-parse FETCH_HEAD)")
  git show FETCH_HEAD:history.json > results/history.json
fi
cd results
python3 ../benchmarks/performance/history.py
tree=$(
  for name in README.md history.json summary.json environment.txt; do
    printf '100644 blob %s\t%s\n' "$(git hash-object -w "$name")" "$name"
  done | git mktree
)
commit=$(git -c user.name='github-actions[bot]' -c user.email='41898282+github-actions[bot]@users.noreply.github.com' \
  commit-tree "$tree" "${parent[@]}" -m "Warm JMH for $GITHUB_SHA")
git push origin "$commit:$ref"
