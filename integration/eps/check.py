"""Check the PDF via Ghostscript's rendered pages, including white-on-transparent marks."""
import sys
from pathlib import Path
from PIL import Image

prefix, width, height = sys.argv[1:]
if Path(prefix + "-2.png").exists():
    raise ValueError("Expected a single page")
with Image.open(prefix + "-1.png") as page:
    if abs(page.width - float(width)*2) > 1 or abs(page.height - float(height)*2) > 1:
        raise ValueError(f"Incorrect crop {page.size} for {prefix}")
    if not page.getchannel("A").getbbox():
        raise ValueError(f"Empty result for {prefix}")
    if Path(prefix).name.startswith("import_eps_text.eps."):
        # The baseline stroke is at y=20. Require ink in both separate letter
        # regions above y=40, so the line alone cannot satisfy this fixture.
        for left, right in ((40, 90), (100, 140)):
            glyph = page.getchannel("A").crop((left, 98, right, 159))
            if sum(1 for value in glyph.getdata() if value > 128) < 100:
                raise ValueError(f"Missing letter in {prefix}")
