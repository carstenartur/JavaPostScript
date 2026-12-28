"""Generate a local RGB lookup grid from two caller-provided ICC profiles."""
import argparse
from pathlib import Path
from PIL import Image, ImageCms

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("cmyk", type=Path)
parser.add_argument("rgb", type=Path)
parser.add_argument("output", type=Path)
parser.add_argument("--grid", type=int, default=16, choices=range(2, 22))
args = parser.parse_args()
n = args.grid
levels = [round(i * 255 / (n - 1)) for i in range(n)]
pixels = bytes(value for c in levels for m in levels for y in levels for k in levels for value in (c,m,y,k))
image = Image.frombytes("CMYK", (n*n, n*n), pixels)
# Pillow before 10.3 exposes the LittleCMS flags through a dictionary.
black_point = (ImageCms.Flags.BLACKPOINTCOMPENSATION if hasattr(ImageCms, "Flags")
               else ImageCms.FLAGS["BLACKPOINTCOMPENSATION"])
converted = ImageCms.profileToProfile(image, str(args.cmyk), str(args.rgb), outputMode="RGB",
                                      renderingIntent=ImageCms.Intent.RELATIVE_COLORIMETRIC,
                                      flags=black_point)
with args.output.open("xb") as stream:
    stream.write(converted.tobytes())
