package io.github.carstenartur.postscript;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.RandomAccess;

import io.github.carstenartur.postscript.GraphicsModel.Drawing;
import io.github.carstenartur.postscript.GraphicsModel.Segment;
import io.github.carstenartur.postscript.GraphicsModel.Matrix;
import io.github.carstenartur.postscript.GraphicsModel.Paint;
import io.github.carstenartur.postscript.Interpreter.DebugCall;

/**
 * Origin of one actual drawing on a debug page. Steps are replay targets before
 * and after the painting instruction. Offsets refer to the unmodified input,
 * or -1 for generated code. Occurrences count visits to the same source token
 * starting at one, even across pages. One instruction can emit many drawings.
 * Calls are ordered from outermost to innermost. The bounded path hints
 * describe construction of the current path. Style hints track the active
 * graphics state, including recent transformations. Neither tracks operands.
 */
public record DrawingTrace(int offset, int step, int afterStep, String operator,
        List<DebugCall> calls, int occurrence, List<Integer> pathOffsets, List<Integer> styleOffsets) {
    public DrawingTrace {
        Objects.requireNonNull(operator);
        calls = List.copyOf(calls);
        pathOffsets = List.copyOf(pathOffsets);
        styleOffsets = List.copyOf(styleOffsets);
    }

    /**
     * Selected once, only for inspect(). The ordinary graphics state has no
     * per-segment checks and no source metadata in drawings or checkpoints.
     */
    static final class Recorder extends GraphicsState {
        private static final int PATH_LIMIT = 64;
        private static final int CALL_LIMIT = 32;
        // Limit auxiliary references across the job even with deep loops.
        // The primary origin is always kept, one entry per actual drawing.
        private int hintsLeft = 262144;

        private static final class Site {
            final String operator;
            final int offset, step, occurrence;
            int afterStep;

            Site(String operator, int offset, int step, int occurrence) {
                this.operator = operator;
                this.offset = offset;
                this.step = step;
                this.occurrence = occurrence;
                afterStep = step + 1;
            }
        }

        private static final class Scope {
            final Site caller;
            final int length;
            int index;

            Scope(Site caller, int length) {
                this.caller = caller;
                this.length = length;
            }
        }

        // A composite operator may still be running when it paints. Freeze the
        // final step only once all its callbacks have returned or replay stops.
        private record Mark(Site site, List<DebugCall> calls, List<Integer> path, List<Integer> style) {
            DrawingTrace freeze() {
                return new DrawingTrace(site.offset, site.step, site.afterStep,
                        site.operator, calls, site.occurrence, path, style);
            }
        }

        private final HashMap<Integer, Integer> visits = new HashMap<>();
        private final ArrayList<Scope> scopes = new ArrayList<>();
        private final ArrayList<Mark> page = new ArrayList<>();
        private List<Mark> lastPage = List.of();
        private Site active = new Site("exec", -1, 0, 1);
        private int completed;

        Recorder(Runnable tick, CmykColorTransform transform) {
            super(tick, null, transform);
            Arrays.fill(attributes, -1);
        }

        void before(String operator, int offset, int step) {
            int occurrence = offset < 0 ? 1 : visits.merge(offset, 1, Integer::sum);
            active = new Site(operator, offset, step, occurrence);
            completed = step + 1;
        }

        void enter(int length) {
            scopes.add(new Scope(active, length));
        }

        void position(int index) {
            scopes.getLast().index = index;
        }

        void leave() {
            active = scopes.removeLast().caller;
            active.afterStep = completed;
        }

        private List<DebugCall> callers() {
            int count = Math.min(Math.min(scopes.size(), CALL_LIMIT), hintsLeft);
            if (count == 0) return List.of();
            hintsLeft -= count;
            var result = new ArrayList<DebugCall>(count);
            for (int i = scopes.size() - count; i < scopes.size(); i++) {
                Scope scope = scopes.get(i);
                Site site = scope.caller;
                result.add(new DebugCall(site.operator, site.offset, scope.index, scope.length));
            }
            return List.copyOf(result);
        }

        @Override void draw(Drawing drawing, boolean usesCurrentPath) {
            super.draw(drawing, usesCurrentPath);
            page.add(new Mark(active, callers(),
                    usesCurrentPath && !drawing.textOutline() ? pathHints() : List.of(), styleHints(drawing)));
        }

        @Override void emitPage() {
            super.emitPage();
            lastPage = List.copyOf(page);
        }

        @Override void erasePage() {
            super.erasePage();
            page.clear();
        }

        List<DrawingTrace> traces() {
            // Mirror debugPage(), including a partially drawn next page and copypage.
            List<Mark> visible = page.isEmpty() ? lastPage : page;
            var result = new ArrayList<DrawingTrace>(visible.size());
            for (Mark mark : visible) result.add(mark.freeze());
            return List.copyOf(result);
        }

        // A persistent history shares prefixes across gsave, VM checkpoints,
        // patterns and temporary paths. No map retains abandoned checkpoints.
        private record Contribution(int offset, boolean move, Contribution previous) {}
        private Contribution history;
        private enum Attribute { COLOR, WIDTH, CAP, JOIN, MITER, DASH }
        private final int[] attributes = new int[Attribute.values().length];
        private Contribution transforms;

        private List<Integer> styleHints(Drawing drawing) {
            if (hintsLeft == 0) return List.of();
            var offsets = new ArrayList<Integer>();
            for (int i = 0; i < attributes.length; i++) {
                if (offsets.size() == hintsLeft) break;
                if (i == Attribute.COLOR.ordinal()) {
                    if (drawing.shading() != null || drawing.raster() != null
                            && drawing.raster().format() != RasterImage.Format.MASK8) continue;
                } else if (drawing.paint() != Paint.STROKE) continue;
                int at = attributes[i];
                if (at >= 0 && at != active.offset && !offsets.contains(at)) offsets.add(at);
            }
            var node = transforms;
            for (int i = 0; node != null && i < 16 && offsets.size() < hintsLeft; i++) {
                int at = node.offset();
                if (at >= 0 && at != active.offset && !offsets.contains(at)) offsets.add(at);
                node = node.previous();
            }
            hintsLeft -= offsets.size();
            return List.copyOf(offsets);
        }

        @Override void initGraphics() {
            super.initGraphics();
            Arrays.fill(attributes, -1);
            transforms = null;
        }
        @Override void setMatrix(Matrix value) {
            super.setMatrix(value);
            transforms = new Contribution(active.offset, false, null);
        }
        @Override void concat(Matrix m) {
            super.concat(m);
            if (transforms == null || transforms.offset() != active.offset)
                transforms = new Contribution(active.offset, false, transforms);
        }
        @Override void rgb(double r, double g, double b) {
            super.rgb(r, g, b);
            attributes[Attribute.COLOR.ordinal()] = active.offset;
        }
        @Override void gray(double value) {
            super.gray(value);
            attributes[Attribute.COLOR.ordinal()] = active.offset;
        }
        @Override void cmyk(double c, double m, double y, double k) {
            super.cmyk(c, m, y, k);
            attributes[Attribute.COLOR.ordinal()] = active.offset;
        }
        @Override void width(double value) {
            super.width(value);
            attributes[Attribute.WIDTH.ordinal()] = active.offset;
        }
        @Override void dash(List<Double> values, double offset) {
            super.dash(values, offset);
            attributes[Attribute.DASH.ordinal()] = active.offset;
        }
        @Override void lineCap(double value) {
            super.lineCap(value);
            attributes[Attribute.CAP.ordinal()] = active.offset;
        }
        @Override void lineJoin(double value) {
            super.lineJoin(value);
            attributes[Attribute.JOIN.ordinal()] = active.offset;
        }
        @Override void miterLimit(double value) {
            super.miterLimit(value);
            attributes[Attribute.MITER.ordinal()] = active.offset;
        }

        private static final class SavedPath extends AbstractList<Segment> implements RandomAccess {
            private final List<Segment> segments;
            private final Contribution history;

            private final Contribution transforms;
            private final int[] attributes;

            SavedPath(List<Segment> segments, Recorder state) {
                this.segments = List.copyOf(segments);
                history = state.history;
                transforms = state.transforms;
                attributes = state.attributes.clone();
            }

            @Override public Segment get(int index) { return segments.get(index); }
            @Override public int size() { return segments.size(); }
        }

        @Override List<Segment> savedPath() {
            return new SavedPath(super.savedPath(), this);
        }

        @Override void apply(Saved saved) {
            super.apply(saved);
            Arrays.fill(attributes, -1);
            if (saved.path() instanceof SavedPath recorded) {
                history = recorded.history;
                transforms = recorded.transforms;
                System.arraycopy(recorded.attributes, 0, attributes, 0, attributes.length);
            } else {
                history = transforms = null;
            }
        }

        private List<Integer> pathHints() {
            if (history == null || hintsLeft == 0) return List.of();
            var offsets = new ArrayList<Integer>();
            int limit = Math.min(PATH_LIMIT, hintsLeft);
            Contribution node = history;
            for (int i = 0; node != null && i < limit; i++, node = node.previous()) {
                int offset = node.offset();
                if (offset >= 0 && offset != active.offset && !offsets.contains(offset))
                    offsets.add(offset);
            }
            hintsLeft -= offsets.size();
            Collections.reverse(offsets);
            return List.copyOf(offsets);
        }

        private void contribute(boolean move) {
            if (move && history != null && history.move() && active.operator.equals("moveto"))
                history = history.previous();
            if (history == null || history.offset() != active.offset || history.move() != move)
                history = new Contribution(active.offset, move, history);
        }

        @Override void move(double x, double y) {
            super.move(x, y);
            contribute(true);
        }

        @Override void line(double x, double y) {
            super.line(x, y);
            contribute(false);
        }

        @Override void curve(double x1, double y1, double x2, double y2, double x3, double y3) {
            super.curve(x1, y1, x2, y2, x3, y3);
            contribute(false);
        }

        @Override void close() {
            super.close();
            if (history != null) contribute(false);
        }

        @Override void clear() {
            super.clear();
            history = null;
        }

        @Override void replacePath(List<Segment> replacement) {
            super.replacePath(replacement);
            switch (active.operator) {
                case "clippath", "ufill", "ueofill", "ustroke" -> history = null;
                default -> { /* Path transformation or append preserves contributions. */ }
            }
            if (replacement.isEmpty()) history = null;
            else contribute(false);
        }
    }
}
