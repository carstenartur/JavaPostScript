package io.github.carstenartur.postscript.imageio;

import io.github.carstenartur.postscript.eps.EpsReader;
import io.github.carstenartur.postscript.render.Viewport;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import javax.imageio.IIOException;

record Header(PostScriptMetadata metadata, int pages) {
    static Header parse(byte[] bytes, ImportProfile profile) throws IOException {
        String source = DscSections.metadata(new String(bytes, StandardCharsets.ISO_8859_1));
        var lines = new BufferedReader(new StringReader(source));
        String first = lines.readLine();
        if (first == null || !PostScriptReaderSpi.matches(first)) throw new IIOException("Missing PS header");
        if (first.contains(" EPSF-")) {
            var reader = new EpsReader(profile.engine(), profile.bytes());
            var program = source.getBytes(StandardCharsets.ISO_8859_1);
            var box = reader.inspectProgram(program, !profile.paper());
            return new Header(new PostScriptMetadata(profile.bounds(box), true), 1);
        }
        int count = -1;
        Viewport box = null;
        Viewport hires = null;
        boolean header = true;
        boolean deferredBox = false;
        int depth = 0;
        for (String line; (line = lines.readLine()) != null;) {
            if (line.startsWith("%%BeginDocument:")) { depth++; continue; }
            if (line.equals("%%EndDocument") && depth > 0) { depth--; continue; }
            if (depth != 0) continue;
            if (line.isBlank()) continue;
            if (line.equals("%%Trailer")) header = true;
            if (line.equals("%%EndComments") || line.startsWith("%%Page:") || !line.startsWith("%")) {
                header = false;
            }
            boolean bounds = line.startsWith("%%BoundingBox:");
            if (!header && !(bounds && deferredBox)) continue;
            if (!line.startsWith("%%") || !line.contains(":")) continue;
            String value = line.substring(line.indexOf(':') + 1).trim();
            if (value.equals("(atend)")) {
                if (bounds) deferredBox = true;
                continue;
            }
            if (line.startsWith("%%Pages:")) {
                count = Integer.parseInt(value.split("\\s+", 2)[0]);
                if (count < 0 || count > profile.pages()) throw new IIOException("Page limit");
            } else if (line.startsWith("%%BoundingBox:") || line.startsWith("%%HiResBoundingBox:")) {
                String[] parts = value.split("\\s+", 5);
                if (parts.length != 4) throw new IIOException("Invalid DSC bounds");
                double x = Double.parseDouble(parts[0]), y = Double.parseDouble(parts[1]);
                var extent = new Viewport(x, y, Double.parseDouble(parts[2]) - x,
                        Double.parseDouble(parts[3]) - y);
                if (line.startsWith("%%HiRes")) hires = extent;
                else { box = extent; deferredBox = false; }
            }
        }
        if (hires != null && (!profile.paper() || box == null)) box = hires;
        if (box == null) box = new Viewport(0, 0, 612, 792);
        return new Header(new PostScriptMetadata(profile.bounds(box), false), count == 0 ? -1 : count);
    }
}
