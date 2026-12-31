# Inspecting print resources

In **Print jobs** choose **Scan job**, then expand **Fonts & resources**.
Expand a face to jump to the output pages using it. The largest image link
jumps to the first occurrence. Results refer to the current job only.

For a local JSON report use the document-core PrintTool with
`inspect ps input.ps`, or call `new PostScriptInput().inspect(stream,612,792)`.
The report counts painted runs, mapping gaps and the first, last and total
pages using each face. Requested aliases show their resolved substitute.
Unsupported mappings are counted as gaps even when an outline paints.
This is a measure of text extraction coverage. It cannot certify glyph shapes.

Raster costs assume four bytes per pixel decoded to ARGB. Repeated draws
count each time. This excludes encoded data and platform overhead. The
inventory contains resource names but excludes printed text. It flags
truncation after 256 faces or substitutions and limits names to 192 UTF-16
units. The browser has an additional two-million-character metadata budget.
