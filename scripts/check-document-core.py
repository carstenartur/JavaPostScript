"""Verify the bundled AFP Java source tree without network access."""
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
source = "document-core/src/main/java"
# git rev-parse e491b8ed6eac5d40ce5b5323afadb15870ff6127:document-core/src/main/java
expected = "fe9aa0ffb73b2044c48a1fa50d9e4b786abee325"
tree = subprocess.check_output(["git", "write-tree", "--prefix=" + source + "/"],
                               cwd=root, text=True).strip()
if tree != expected:
    sys.exit("Bundled document-core differs from the reviewed AFP source tree")
subprocess.run(["git", "diff", "--exit-code", "--", source], cwd=root, check=True)
if subprocess.check_output(["git", "ls-files", "--others", "--", source], cwd=root):
    sys.exit("Untracked files in bundled document-core")
print("Verified AFP document-core source tree", tree)
