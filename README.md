# JavaPostScript
### PNG compression profiles

The EPS raster CLI accepts `-Dpostscript.pngProfile=DEFAULT|COMPACT|BALANCED|FAST|UNCOMPRESSED`. All profiles are lossless. DEFAULT preserves the existing ImageIO behavior; FAST uses compression quality 0.9, BALANCED 0.75, COMPACT 0.0, and UNCOMPRESSED 1.0. Compression quality controls encoding effort, not pixel fidelity. Java applications can use `PngOutput.write(image, path, profile)`. Faster profiles may produce larger files. See [compression study](benchmarks/png-document-2026-12-25.md).
