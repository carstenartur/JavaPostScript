"""Verify the bundled AFP Java source tree without network access."""
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
source = "document-core/src/main/java"
# git rev-parse 45b3e2e222f33bf18900dc7a19d5831562b24c7e:document-core/src/main/java
expected = "6ea234c2dbab2ed18c200d0a6257686ef65f3296"
tree = subprocess.check_output(["git", "write-tree", "--prefix=" + source + "/"],
                               cwd=root, text=True).strip()
if tree != expected:
    sys.exit("Bundled document-core differs from the reviewed AFP source tree")
subprocess.run(["git", "diff", "--exit-code", "--", source], cwd=root, check=True)
if subprocess.check_output(["git", "ls-files", "--others", "--", source], cwd=root):
    sys.exit("Untracked files in bundled document-core")
print("Verified AFP document-core source tree", tree)
