package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/** Immutable source/geometry association for exactly one inspected frame. */
public final class InspectionSession {
    private final Page page;
    private final List<DrawingTrace> origins;

    public InspectionSession(Interpreter.Inspection inspection) {
        page = inspection.frame().page();
        origins = List.copyOf(inspection.drawings());
        if (origins.size() != page.drawings().size())
            throw new IllegalArgumentException("Inconsistent drawing trace");
    }

    public int size() { return origins.size(); }
    public DrawingTrace origin(int index) { return origins.get(index); }

    public List<Integer> at(double x, double y, double unitsPerPixel) {
        return DrawingHitTester.at(page, new Point(x, y), unitsPerPixel);
    }

    /** Source positions are raw input offsets. Generated code has no source token. */
    public List<Integer> from(int offset) {
        if (offset < 0) return List.of();
        var hits = new ArrayList<Integer>();
        for (int i = 0; i < origins.size(); i++) {
            var origin = origins.get(i);
            if (origin.offset() == offset || origin.pathOffsets().contains(offset)
                    || origin.styleOffsets().contains(offset) || calledFrom(origin, offset)) hits.add(i);
        }
        return List.copyOf(hits);
    }

    private static boolean calledFrom(DrawingTrace origin, int offset) {
        for (var call : origin.calls()) if (call.offset() == offset) return true;
        return false;
    }

    /** Reuse the original clip, stroke and transforms for a separate selection layer. */
    public Page selection(List<Integer> indices) {
        var selected = new ArrayList<Drawing>();
        for (int i : indices) selected.add(page.drawings().get(i));
        return new Page(selected, page.pageSize(), page.sides());
    }
}
