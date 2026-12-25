# Benchmark scopes

Primary library comparison: warmed Java JVM versus initialized libgs in a persistent native host. Exclude host startup and one-time engine initialization for both. Include equivalent per-document reset, EPS input, rasterization, PNG encoding and output IO. Validate dimensions and reference quality. Measure independent documents, not repeated pages with leaked VM state. Report throughput, latency, allocation where available, and resident memory separately.

Secondary integration comparison: warmed Java library versus external Ghostscript process per document. This represents Java applications invoking the CLI. Existing run 51820936589 shows 3.8–39.1x lower latency for Java in this scope only.

Tertiary CLI comparison: fresh JVM versus fresh Ghostscript process. Report separately; do not treat this as the primary library benchmark.

Implementation milestone: native libgs harness using documented gsapi lifecycle, with explicit per-document isolation and validated EPS crop/PNG output. If libgs requires instance recreation for isolation, include that cost and report it. Use same runner, input hashes, warmup and measurement budget. Do not claim engine superiority before measurement.
