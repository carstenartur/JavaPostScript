"""Verify the bundled AFP Java source tree without network access."""
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
source = "document-core/src/main/java"
# git rev-parse a446238a103f0aa210228fa03c5dc3406af9bf0f:document-core/src/main/java
expected = "da0829165f5b8f44669c9490ed7a5d2f9b20d3df"
tree = subprocess.check_output(["git", "write-tree", "--prefix=" + source + "/"],
                               cwd=root, text=True).strip()
if tree != expected:
    sys.exit("Bundled document-core differs from the reviewed AFP source tree")
subprocess.run(["git", "diff", "--exit-code", "--", source], cwd=root, check=True)
if subprocess.check_output(["git", "ls-files", "--others", "--", source], cwd=root):
    sys.exit("Untracked files in bundled document-core")
print("Verified AFP document-core source tree", tree)
