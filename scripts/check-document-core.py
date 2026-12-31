"""Verify the bundled AFP Java source tree without network access."""
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
source = "document-core/src/main/java"
# git rev-parse 3e39a2565d4f2f31da0fd353160ce39510ebfa0b:document-core/src/main/java
expected = "d786c7d18d4821f4169b421c7c10d1adad2934c9"
tree = subprocess.check_output(["git", "write-tree", "--prefix=" + source + "/"],
                               cwd=root, text=True).strip()
if tree != expected:
    sys.exit("Bundled document-core differs from the reviewed AFP source tree")
subprocess.run(["git", "diff", "--exit-code", "--", source], cwd=root, check=True)
if subprocess.check_output(["git", "ls-files", "--others", "--", source], cwd=root):
    sys.exit("Untracked files in bundled document-core")
print("Verified AFP document-core source tree", tree)
