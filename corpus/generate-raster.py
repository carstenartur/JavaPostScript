"""Generate deterministic RGB EPS with bounded scanline source procedures."""
import sys
from pathlib import Path

width, height = map(int, sys.argv[1:3])
if not (1 <= width <= 3840 and 1 <= height <= 2160):
    raise ValueError("fixture dimensions outside supported study range")
with Path(sys.argv[3]).open("w", encoding="ascii") as out:
    out.write(f"%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: 0 0 {width} {height}\n%%EndComments\n")
    out.write(f"/row {width*3} string def\n{width} {height} scale\n")
    out.write(f"{width} {height} 8 [{width} 0 0 -{height} 0 {height}]\n")
    out.write("{currentfile row readhexstring pop} false 3 colorimage\n")
    for y in range(height):
        row = bytes(v for x in range(width) for v in (x*255//max(1,width-1),y*255//max(1,height-1),(x^y)&255))
        hexrow = row.hex()
        for start in range(0,len(hexrow),120):
            out.write(hexrow[start:start+120]+"\n")
    out.write("showpage\n%%EOF\n")
