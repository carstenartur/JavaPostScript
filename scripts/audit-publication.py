"""Read-only indicator scan. Use a full mirror for --history. No file contents are logged."""
import argparse
from collections import Counter
from pathlib import Path
import re
import subprocess
import zipfile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--history", action="store_true")
parser.add_argument("--artifacts", type=Path)
args = parser.parse_args()
patterns = {
    "private-key": rb"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----",
    "token": rb"(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{40,}|AKIA[A-Z0-9]{16})",
    "home": rb"/(?:home|Users)/[A-Za-z0-9_.-]+/",
    "fonts": rb"(?m)^%%BeginFont:",
    "type3-font": rb"/FontType\s+3\b",
    "font-dictionary": rb"/FontName\s+/[^\s]+",
    "prologues": rb"(?m)^%%BeginProcSet:",
}
limit = 50_000_000


def scan(raw):
    return {name for name, pattern in patterns.items() if re.search(pattern, raw)}


def git(*command):
    return subprocess.check_output(["git", *command])


counts = Counter()
if args.history:
    if git("rev-parse", "--is-shallow-repository").strip() != b"false":
        raise SystemExit("Full history required")
    ids = git("rev-list", "--objects", "--no-object-names", "--all").splitlines()
    with subprocess.Popen(["git", "cat-file", "--batch"], stdin=subprocess.PIPE, stdout=subprocess.PIPE) as proc:
        for oid in ids:
            proc.stdin.write(oid + b"\n")
            proc.stdin.flush()
            _, kind, size = proc.stdout.readline().split()
            if int(size) > limit:
                proc.kill()
                raise SystemExit("Manual review required for large object " + oid.decode())
            raw = proc.stdout.read(int(size))
            if len(raw) != int(size) or proc.stdout.read(1) != b"\n":
                raise SystemExit("Incomplete object")
            counts[kind.decode()] += 1
            findings = scan(raw)
            if findings:
                print(oid.decode(), sorted(findings))
                counts.update(findings)
        proc.stdin.close()
        if proc.wait():
            raise SystemExit("Incomplete history")
else:
    for name in git("ls-files", "-z").decode().split("\0"):
        if name:
            path = Path(name)
            if path.is_symlink() or path.stat().st_size > limit:
                raise SystemExit("Manual review required for " + name)
            findings = scan(path.read_bytes())
            if findings:
                print(name, sorted(findings))
            counts.update(findings)
            counts["files"] += 1
print("Source", dict(counts))
if args.artifacts:
    artifacts = Counter()
    for path in args.artifacts.glob("*.zip"):
        seen = set()
        with zipfile.ZipFile(path) as archive:
            if sum(item.file_size for item in archive.infolist()) > 10 * limit:
                raise SystemExit("Oversized archive")
            for item in archive.infolist():
                if item.file_size > limit:
                    raise SystemExit("Oversized archive member")
                seen.update(scan(archive.read(item)))
                artifacts["members"] += 1
        artifacts.update(seen)
        artifacts["archives"] += 1
    if not artifacts:
        raise SystemExit("No archives found")
    print("Artifacts", dict(artifacts))
    counts.update(artifacts)
if counts["private-key"] or counts["token"]:
    raise SystemExit("Potential credential requires review")
