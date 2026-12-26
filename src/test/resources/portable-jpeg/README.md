# Synthetic JPEG regression fixtures

These two original 37-by-29-pixel synthetic gradient images were generated with Pillow 13.0.0, using progressive JPEG encoding and restart markers. They contain no third-party artwork or photographs. The RGB fixture contains SOF2, DRI and 30 restart markers; the CMYK fixture contains SOF2, DRI and 108 restart markers. The regression test compares decoded component samples with the JDK ImageIO decoder.

The third fixture, progressive-ycck.jpg, is an original 37-by-29 gradient created with ImageMagick using CMYK, plane interlace, and quality 91. It contains Adobe APP14 transform 2 and SOF2.
