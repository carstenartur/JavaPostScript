"""Emit a CIDFontType 2 resource for one instance of a trusted variable TrueType font."""
import argparse
import io
import math
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont


def instance(font, settings):
    if "glyf" not in font or "fvar" not in font:
        raise ValueError("A variable glyf-based TrueType font is required")
    if font["OS/2"].fsType & (0x0002 | 0x0200):
        raise ValueError("Restricted or bitmap-only embedding")
    axes = {a.axisTag: a for a in font["fvar"].axes}
    coords = {}
    for pair in settings:
        tag, value = pair.split("=", 1)
        if tag in coords or tag not in axes:
            raise ValueError("Duplicate or unknown axis: " + tag)
        n = float(value)
        if not math.isfinite(n) or not axes[tag].minValue <= n <= axes[tag].maxValue:
            raise ValueError("Axis outside the design space: " + tag)
        coords[tag] = n
    for tag, axis in axes.items():
        coords.setdefault(tag, axis.defaultValue)
    result = instantiateVariableFont(font, coords)
    result.flavor = None
    if "fvar" in result or "gvar" in result:
        raise ValueError("Incomplete instancing")
    return result


def resource(font):
    buf = io.BytesIO()
    font.save(buf)
    data = buf.getvalue()
    if len(data) > 1_000_000:
        raise ValueError("Instance exceeds the embedded font limit")
    chunks = "\n".join("<" + data[i:i+32000].hex() + ">" for i in range(0, len(data), 32000))
    head = font["head"]
    bounds = f"[{head.xMin} {head.yMin} {head.xMax} {head.yMax}]"
    return (f"/Instance << /CIDFontType 2 /CIDCount {len(font.getGlyphOrder())} "
            f"/CIDFontName /Instance /FontType 42 /FontBBox {bounds} "
            "/CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> "
            "/GDBytes 2 /Encoding 256 array /CharStrings << /.notdef 0 >> "
            f"/CIDMap 0 /FontMatrix [1 0 0 1 0 0] /sfnts [\n{chunks}\n] >> /CIDFont defineresource pop")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("font")
    parser.add_argument("axis", nargs="*", metavar="TAG=VALUE")
    args = parser.parse_args()
    with TTFont(args.font, recalcTimestamp=False) as source:
        print(resource(instance(source, args.axis)))
