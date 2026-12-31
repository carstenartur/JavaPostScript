# Investigate a slow print job

## Find an expensive page

Choose **Scan job** in Print jobs and expand **Page performance**. The report lists interpretation and raster times separately. Each bar uses the slowest combined page time as its maximum. The median and 95th percentile use nearest ranks. Select a page to see its preview and exact split.

Choose **Pin scan** to keep just the numeric timings in this tab. Open a revised job, scan again and choose **Largest slowdown**. Differences use output page numbers. Check for insertions or moved pages before attributing a slowdown to a change. **Discard scan** removes the baseline.

Scan times include analysis overhead. They can vary with the browser, machine load, cache state and clock resolution. Keep paper, fonts and other settings consistent. Use repeated local runs when comparing small changes.

## Identify the code responsible

In the playground, enable profiling and render the program. Expand **Flame graph, memory timeline & object heatmap**. Select a rectangle or use the location menu and **Show source** to navigate to a captured token.

* **Flame graph** starts at the program and grows upward through nested procedure calls. Each bar combines calls along a single path. Width shows total interpreter work or measured replay time, including calls inside it. Self cost excludes those nested calls. Siblings appear in first-visit order. The graph folds excess calls into their nearest captured parent beyond 2,048 paths or 48 nested levels.
* **VM timeline** samples the logical VM at instruction boundaries. The horizontal axis measures cumulative interpreter work. On long runs, the profiler keeps every second sample when its 512-entry buffer fills and increases the interval. The last boundary is always included. **Show peak** uses an independent peak measurement even when an intermediate spike falls between samples.
* **Object heatmap** also requires drawing tracing. The color of a drawing reflects the work of its source line. All drawings from that line share the value. Boxes use the control points of paths or the corners of placed images. Clipping, stroke expansion, shading and occlusion can affect the actual printed region. The chart inspects up to 512 drawings and 100,000 path segments.

Use **Pin baseline** on a completed profile to compare replay time, total work, memory and the 20 largest line changes after editing. Line matching is positional. Program names, source offsets, sampled VM values and drawing bounds may be present in exported profile JSON.

In the JSON report, each `paths` entry contains the parent index, procedure index, self work and self nanoseconds. Both indices are zero-based. The root uses −1 for both. Each `timeline` entry contains cumulative work, logical VM and the originating source offset. Each `objects` entry contains the one-based drawing number, source offset, left, bottom, right and top coordinates in page points, and the source line.
