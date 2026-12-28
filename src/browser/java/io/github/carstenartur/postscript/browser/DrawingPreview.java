package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.postscript.InspectionSession;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.render.SvgRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.util.ArrayList;
import java.util.List;

/** Wire adapter for bounded queries on one preview. Never injects attributes into exported SVG. */
record DrawingPreview(InspectionSession session, Viewport viewport) {
    DrawingPreview(Interpreter.Inspection inspection, Viewport viewport) {
        this(new InspectionSession(inspection), viewport);
    }

    static String indices(List<Integer> items) {
        var out = new StringBuilder();
        for (int item : items) {
            if (!out.isEmpty()) out.append(',');
            out.append(item);
        }
        return out.toString();
    }

    // Header, then one row per caller and a standalone selection SVG.
    String describe(int index, String selection) {
        if (selection.length() > 700000) throw new IllegalArgumentException("Selection too large");
        var selected = new ArrayList<Integer>();
        int previous = -1;
        for (var item : selection.split(",")) {
            int id = Integer.parseInt(item);
            if (id <= previous || id >= session.size()) throw new IllegalArgumentException("Invalid drawing");
            selected.add(id);
            previous = id;
        }
        var trace = session.origin(index);
        var out = new StringBuilder();
        out.append(trace.offset()).append('\t').append(trace.step()).append('\t')
                .append(trace.afterStep()).append('\t').append(trace.occurrence()).append('\t')
                .append(BrowserApi.field(trace.operator())).append('\t')
                .append(indices(trace.pathOffsets())).append('\t')
                .append(indices(trace.styleOffsets())).append('\t').append(trace.calls().size()).append('\n');
        for (var call : trace.calls()) {
            out.append(call.offset()).append('\t').append(BrowserApi.field(call.name())).append('\n');
        }
        return out.append(new SvgRenderer().render(session.selection(selected), viewport)).toString();
    }
}
