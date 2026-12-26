"""Generate an EPS plot and exercise Type 3 glyphs without importing a font."""
from io import BytesIO
from pathlib import Path
import re
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

out = Path("target/corpus")
out.mkdir(parents=True, exist_ok=True)
path = out / "matplotlib-lines.eps"
path.unlink(missing_ok=True)
fig, ax = plt.subplots(figsize=(3, 2))
ax.plot([0, 1, 2, 3], [0, 2, 1, 3])
ax.set_xticks([])
ax.set_yticks([])
data = BytesIO()
fig.savefig(data, format="eps")
plt.close(fig)
plot = data.getvalue()
if re.search(rb"/(?:FontType|FontName|CharStrings|sfnts)\b|%%BeginFont|%%BeginResource:\s*font|\b(?:findfont|selectfont|definefont)\b", plot):
    raise ValueError("Unexpected font in generated plot")
if plot.count(b"showpage") != 1:
    raise ValueError("Expected a single EPS page")

# Original triangle and square, in the lower margin. No system font lookup.
marks = b"""gsave
/PlotMarks 12 dict dup begin
/FontType 3 def
/FontMatrix [0.001 0 0 0.001 0 0] def
/FontBBox [0 0 800 800] def
/Encoding 256 array def
0 1 255 { Encoding exch /.notdef put } for
Encoding 65 /triangle put Encoding 66 /square put
/CharProcs 3 dict dup begin
/.notdef {} def
/triangle { newpath 0 0 moveto 800 0 lineto 400 800 lineto closepath fill } bind def
/square { 0 0 800 800 rectfill } bind def
end def
/BuildGlyph { 1000 0 0 0 800 800 setcachedevice exch /CharProcs get exch get exec } bind def
/BuildChar { 1 index /Encoding get exch get 1 index /BuildGlyph get exec } bind def
end definefont 9 scalefont setfont
0 setgray 95 4 moveto (ABA) show
grestore
"""
path.write_bytes(plot.replace(b"showpage", marks + b"showpage"))
