"""Verify the bundled AFP Java source tree without network access."""
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
source = "document-core/src/main/java"
# git rev-parse f21e682dc114ad2cc00b9d7b92ec94d5b2815e75:document-core/src/main/java
expected = "a1e202342a16e6cdd1e058eeda5122b9c02908bb"
tree = subprocess.check_output(["git", "write-tree", "--prefix=" + source + "/"],
                               cwd=root, text=True).strip()
if tree != expected:
    sys.exit("Bundled document-core differs from the reviewed AFP source tree")
subprocess.run(["git", "diff", "--exit-code", "--", source], cwd=root, check=True)
if subprocess.check_output(["git", "ls-files", "--others", "--", source], cwd=root):
    sys.exit("Untracked files in bundled document-core")
print("Verified AFP document-core source tree", tree)
