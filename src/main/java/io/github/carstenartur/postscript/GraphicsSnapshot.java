package io.github.carstenartur.postscript;

import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * A bounded, read-only snapshot at a debugger halt. All fields are fixed
 * literals, booleans or numbers. Never include a PostScript string here.
 *
 * PLRM §4.2, Table 4.1 identifies the current transformation, line parameters and clipping path.
 * The debugger selects a subset for its own JSON representation.
 */
final class GraphicsSnapshot {
    private static final int MAX_DASH = 64;
    private static final int MAX_CLIPS = 32;
    private static final int MAX_SEGMENTS = 1024;

    private GraphicsSnapshot() {}

    static String json(GraphicsState state) {
        var matrix = state.matrix();
        var rgb = state.color();
        var dash = state.dash();
        int depth = 0;
        for (var clip = state.clip(); clip != null; clip = clip.parent()) depth++;
        var result = new StringBuilder();
        result.append("{\"matrix\":")
                .append(vector(matrix.a(), matrix.b(), matrix.c(), matrix.d(), matrix.e(), matrix.f()))
                .append(",\"rgb\":").append(vector(rgb.red(), rgb.green(), rgb.blue()))
                .append(",\"pattern\":").append(state.patternSpace())
                .append(",\"width\":").append(number(state.width()))
                .append(",\"cap\":").append(state.lineCap())
                .append(",\"join\":").append(state.lineJoin())
                .append(",\"miter\":").append(number(state.miterLimit()))
                .append(",\"phase\":").append(number(state.dashOffset()))
                .append(",\"dashCount\":").append(dash.size())
                .append(",\"dash\":");
        if (dash.size() > MAX_DASH) {
            result.append("null");
        } else {
            result.append('[');
            for (int i = 0; i < dash.size(); i++) {
                if (i != 0) result.append(',');
                result.append(number(dash.get(i)));
            }
            result.append(']');
        }
        return result.append(",\"clipCount\":").append(depth)
                .append(",\"clips\":").append(depth > MAX_CLIPS ? "null" : clips(state.clip()))
                .append('}').toString();
    }

    private static String number(double value) {
        return Double.isFinite(value) ? Double.toString(value) : "null";
    }

    private static String vector(double... values) {
        var result = new StringBuilder("[");
        for (double value : values) {
            if (result.length() > 1) result.append(',');
            result.append(number(value));
        }
        return result.append(']').toString();
    }

    // Already in page space. Applying the current CTM again would move old clips.
    // On overflow omit the entire intersection rather than showing a larger area.
    private static String clips(Clip first) {
        var result = new StringBuilder("[");
        int remaining = MAX_SEGMENTS;
        for (var clip = first; clip != null; clip = clip.parent()) {
            var path = clip.path();
            if (path.size() > remaining) return "null";
            remaining -= path.size();
            if (result.length() > 1) result.append(',');
            result.append("{\"evenOdd\":").append(clip.evenOdd()).append(",\"path\":\"");
            for (var segment : path) {
                switch (segment) {
                    case Move m -> point(result.append('M'), m.point());
                    case Line l -> point(result.append('L'), l.point());
                    case Curve c -> {
                        point(result.append('C'), c.first());
                        point(result.append(' '), c.second());
                        point(result.append(' '), c.end());
                    }
                    case Close ignored -> result.append('Z');
                }
            }
            result.append("\"}");
        }
        return result.append(']').toString();
    }

    private static void point(StringBuilder out, Point point) {
        out.append(point.x()).append(' ').append(point.y());
    }
}
