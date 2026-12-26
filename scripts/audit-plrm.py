"""Compare the transcribed PLRM operator summary with the runtime inventory."""
from pathlib import Path
import csv

docs = Path(__file__).resolve().parents[1] / "docs"
names = [name for line in (docs / "plrm-8.1.txt").read_text().splitlines()
         if not line.startswith("#") for name in line.split()]
if len(names) != len(set(names)) or len(names) != 343:
    raise SystemExit("Check the source transcription for omissions or duplicates")
with (docs / "conformance.tsv").open() as source:
    registered = {row["operator"] for row in csv.DictReader(source, delimiter="\t")
                  if row["status"] != "missing"}
special = {"errordict", "$error", "StandardEncoding", "GlobalFontDirectory", "UserObjects"}
executive = {"start", "executive", "echo", "prompt"}
missing = set(names) - registered - special - executive
print(f"PLRM summary: {len(names)} distinct names, {len(registered.intersection(names))} registered")
print("Dictionary entries (UserObjects created on demand):", *sorted(special))
print("Unimplemented interactive/startup names:", *sorted(executive))
if missing:
    raise SystemExit("Unclassified: " + ", ".join(sorted(missing)))
