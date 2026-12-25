# Browser and npm portability

The portable SVG facade is a JVM-tested entry point, not yet a TeaVM export.
Keep interpreter, graphics model and SVG rendering independent of java.desktop.
Java2D raster and font adapters are JVM-only. A portable font provider must supply
licensed font metrics and outlines; missing fonts must fail explicitly.

Next steps:
- Pin a TeaVM version compatible with the emitted Java class files; test Java 25 support rather than assume it.
- Add an opt-in Maven profile for JavaScript compilation and a minimal exported facade.
- Run Node smoke tests and compare SVG with JVM output on the same fixtures.
- Test the real Matplotlib EPS corpus, error propagation, execution limits and output size.
- Add TypeScript declarations and an npm package with explicit viewport and budget.
- Benchmark JavaScript and WebAssembly separately with equivalent output and workload.
- Keep the npm publication separate from build verification; do not publish before approval.

Browser consumers should treat SVG as untrusted output and enforce input and output limits.
