# External PostScript and EPS comparison

Run locally with JDK 25, Ghostscript 10.05.1 and Python with Pillow. Keep input documents outside the repository. Treat downloaded PostScript as untrusted code. Use an isolated environment with no credentials or network and with time, memory and disk limits.

The frozen manifest identifies 1,000 individual files by SHA-256, source URL, archive member and DSC viewport. It contains 877 EPSF headers and 123 other PS headers. There are 909 Debian examples and 91 figures from arXiv source packages, across 121 archive URLs. Source families and figures from the same paper can be related. There is no claim of independent authorship, printer coverage or a representative market sample.

Selection requires a usable bounding box and a nonblank Ghostscript reference. Reject declared multi-page inputs. Deduplicate content and cropped RGB thumbnails, then reject cropped 16 by 16 mean hashes within three bits of an earlier selection. Balance sources with a seeded round robin. Freeze before testing Java. This set is now a regression corpus.

Compile benchmarks/RealRaster.java against the built JAR. Pass input, output PNG, x, y, width, height in points and dpi. The runner uses 12 million steps, a 256 MiB Java heap, one active processor and FAST PNG. Ghostscript uses png16m with 4-bit graphics and text antialiasing, a fixed viewport, translated origin, first page only and one rendering thread. Use a new process per document, alternate order by hash parity and measure wall time through PNG close. The five concurrent workers process separate pairs. These are cold latencies across files, including startup and contention. The memory limits are different mechanisms.

Report failures and blank output separately. Composite Java over white and compare 8-bit RGB. Divide the sum of absolute channel errors by 765 times the pixel count and separately by the total channel distance of the reference from white. Require both scores at most 0.02 and 0.20 respectively for a diagnostic pass. A pass can still hide missing text. Check exact equality separately.

For the operator audit run `java -cp target/classes benchmarks/OperatorProbe.java` at the repository root. The probe compares system dictionary types and selected empty-stack errors. CMap operators depend on dictionary context. Use the Ghostscript integration suite for valid programs. Neither test establishes full language conformance.

The five-plate fixture uses a 100 by 20 point viewport at 72 dpi with Ghostscript tiffsep. Compare the four process plates and Varnish independently with InkPlateRenderer. For ICC comparisons record black point compensation, intent and profiles with the measurements.
