"""Append recent paired changes to the main dashboard, independently of runner speed."""
import json
from pathlib import Path

path = Path("history.json")
history = json.loads(path.read_text()) if path.exists() else []
current = json.loads(Path("summary.json").read_text())
history = [current] + [r for r in history if r["head"] != current["head"]][:11]
path.write_text(json.dumps(history, indent=2) + "\n")
with Path("README.md").open("a") as out:
    print("\n## Recent main changes\n", file=out)
    print("Time change against each push's own base. Different runners make absolute times across rows unreliable.\n", file=out)
    labels = current["cases"]
    print("| Commit | " + " | ".join(labels) + " |", file=out)
    print("|---" + "|---:" * len(labels) + "|", file=out)
    for row in history:
        sha = row["head"]
        values = [row["cases"].get(k, {}).get("time_delta", "—") for k in labels]
        print(f"| [{sha[:9]}](https://github.com/carstenartur/JavaPostScript/commit/{sha}) | "
              + " | ".join(values) + " |", file=out)
