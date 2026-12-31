package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

import io.github.carstenartur.postscript.ExecutionProfile.Condition;
import io.github.carstenartur.postscript.ExecutionProfile.Hotspot;
import io.github.carstenartur.postscript.ExecutionProfile.Line;
import io.github.carstenartur.postscript.Interpreter.Opcode;

/** Per-replay accounting. No additional interpreter ticks or operator hooks.
 * Sample before the next instruction so a pause never charges that token.
 * The final sample also accounts for the last instruction and faults. */
final class ProfileCollector {
    private static final int MAX_LINES = 4096;
    private static final int MAX_PROCEDURES = 512;
    private static final class Cost {
        final int offset;
        int hits, work;
        long growth, released, nanos;
        Cost(int offset) { this.offset = offset; }
    }

    private static final class Counter {
        final String name;
        final int offset;
        int calls, work, index;
        long nanos, childWork, childNanos;
        Counter(String name, int offset) {
            this.name = name;
            this.offset = offset;
        }
        Hotspot summary() {
            return new Hotspot(name, offset, calls, work, work + childWork, nanos, nanos + childNanos);
        }
    }

    private record Body(int offset, String name) {}

    // Keep the caller instruction during each callback. A repeat can invoke
    // its body again without executing the repeat token a second time.
    private static final class Call {
        final Call parent;
        final Counter procedure;
        final ProfileHistory.Path path;
        final int startWork;
        final long startNanos;
        Cost line;
        Counter operator;
        String name;
        Call(Call parent, Counter procedure, int work, long nanos, ProfileHistory.Path path) {
            this.path = path;
            this.parent = parent;
            this.procedure = procedure;
            this.startWork = work;
            this.startNanos = nanos;
        }
    }

    final ResourceUsage resources;
    final Condition condition;
    private final int budget;
    private final int[] starts;
    private final LinkedHashMap<Integer,Cost> lines = new LinkedHashMap<>();
    private final LinkedHashMap<Body,Counter> procedures = new LinkedHashMap<>();
    private final LinkedHashMap<Opcode,Counter> operators = new LinkedHashMap<>();
    private final ProfileHistory history = new ProfileHistory();
    private Call call = new Call(null, null, 0, 0, history.root);
    private long elapsedNanos, sampledAt;
    private final long threshold;
    private final DrawingHitTester.Probe probe;
    private int previousPages;
    private int work, peakStack, peakOffset = -1, previousOffset = -1, previousDrawings;
    private long previousVm, peakVm;
    private Object previousValue;
    private Cost active;
    private boolean truncated;
    private String reason = "";
    private String graphicsJson;
    private ExecutionProfile.Memory memory;

    ProfileCollector(String source, int budget, Condition condition, ResourceUsage resources) {
        this.resources = resources;
        this.budget = budget;
        this.condition = Objects.requireNonNull(condition);
        threshold = switch (condition.trigger()) {
            case VM, DRAWINGS, PAGE -> Long.parseLong(condition.argument());
            default -> 0;
        };
        probe = switch (condition.trigger()) {
            case POINT, REGION -> new DrawingHitTester.Probe(condition.argument(),
                    condition.trigger() == ExecutionProfile.Trigger.REGION);
            default -> null;
        };
        starts = lineStarts(source);
    }

    private static int[] lineStarts(String source) {
        int[] positions = new int[64];
        int size = 1;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c != '\n' && c != '\r') continue;
            if (c == '\r' && i + 1 < source.length() && source.charAt(i + 1) == '\n') i++;
            if (size == positions.length) positions = Arrays.copyOf(positions, size * 2);
            positions[size++] = i + 1;
        }
        return Arrays.copyOf(positions, size);
    }

    void start(int offset, Opcode op, String name) {
        int index = Arrays.binarySearch(starts, offset);
        int line = index >= 0 ? index + 1 : -index - 1;
        if (lines.size() >= MAX_LINES && !lines.containsKey(line) && line != 0) {
            line = 0;
            truncated = true;
        }
        active = lines.get(line);
        if (active == null) {
            active = new Cost(line == 0 ? -1 : offset);
            lines.put(line, active);
        }
        active.hits++;
        previousOffset = offset;
        call.line = active;
        call.name = name;
        call.operator = op == null ? null : operators.computeIfAbsent(op, key -> new Counter(key.text, offset));
        if (call.operator != null) call.operator.calls++;
        sampledAt = System.nanoTime();
    }

    void enter(int remaining, List<Integer> positions) {
        sample(remaining);
        int offset = positions == null || positions.isEmpty() ? -1 : positions.getFirst();
        var key = new Body(offset, call.name == null ? "exec" : call.name);
        Counter procedure = procedures.get(key);
        if (procedure == null) {
            if (procedures.size() >= MAX_PROCEDURES) {
                truncated = true;
                key = new Body(-1, "(other procedures)");
            }
            procedure = procedures.computeIfAbsent(key, k -> {
                var added = new Counter(k.name(), k.offset());
                added.index = procedures.size();
                return added;
            });
        }
        procedure.calls++;
        // Once a call is folded into its parent, fold the entire subtree.
        // Reusing a known child here could credit it to an unrelated sibling.
        boolean folded = call.parent != null && call.path == call.parent.path;
        var path = folded ? call.path : history.enter(call.path, procedure.index);
        call = new Call(call, procedure, work, elapsedNanos, path);
    }

    void leave(int remaining) {
        // A paused frame has already been captured before stack unwinding.
        if (memory == null) sample(remaining);
        int nestedWork = work - call.startWork;
        long nestedNanos = elapsedNanos - call.startNanos;
        call = call.parent;
        if (call.procedure != null) {
            call.procedure.childWork += nestedWork;
            call.procedure.childNanos += nestedNanos;
        }
        if (call.operator != null) {
            call.operator.childWork += nestedWork;
            call.operator.childNanos += nestedNanos;
        }
    }

    private void sample(int remaining) {
        int used = budget - Math.max(remaining, 0);
        long now = System.nanoTime();
        if (call.line != null) {
            int units = used - work;
            long nanos = Math.max(0L, now - sampledAt);
            elapsedNanos += nanos;
            call.path.charge(units, nanos);
            call.line.work += units;
            call.line.nanos += nanos;
            if (call.procedure != null) {
                call.procedure.work += units;
                call.procedure.nanos += nanos;
            }
            if (call.operator != null) {
                call.operator.work += units;
                call.operator.nanos += nanos;
            }
        }
        work = used;
        sampledAt = now;
    }

    boolean boundary(int remaining, long vm, int stack, GraphicsState graphics,
                     Opcode next, Object watched, boolean enabled) {
        sample(remaining);
        history.sample(work, vm, previousOffset);
        int drawings = graphics.drawingCount();
        int pages = graphics.emittedPages();
        if (active != null) {
            active.growth += Math.max(0L, vm - previousVm);
            active.released += Math.max(0L, previousVm - vm);
        }
        if (vm > peakVm) {
            peakVm = vm;
            peakOffset = previousOffset;
        }
        peakStack = Math.max(peakStack, stack);
        boolean hit = enabled && switch (condition.trigger()) {
            case NONE -> false;
            case OPERATOR -> next != null && next.text.equals(condition.argument());
            case VM -> previousVm < threshold && vm >= threshold;
            case DRAWINGS -> previousDrawings < threshold && drawings >= threshold;
            case PAGE -> previousPages < threshold && pages >= threshold;
            case POINT, REGION -> painted(graphics);
            case VARIABLE -> active != null && !sameBinding(previousValue, watched);
        };
        if (hit && reason.isEmpty()) reason = switch (condition.trigger()) {
            case OPERATOR -> "Before " + condition.argument();
            case VM -> "VM reached " + vm + " units";
            case DRAWINGS -> "Page reached " + drawings + " drawings";
            case PAGE -> "Emitted page " + threshold;
            case POINT -> "Painted point " + condition.argument();
            case REGION -> "Painted region sample " + condition.argument();
            case VARIABLE -> "/" + condition.argument() + " changed";
            case NONE -> "";
        };
        previousVm = vm;
        previousDrawings = drawings;
        previousPages = pages;
        previousValue = watched;
        active = null;
        return hit;
    }

    private boolean painted(GraphicsState graphics) {
        try {
            return probe.matches(graphics, previousDrawings);
        } catch (IllegalArgumentException ex) {
            // A geometric query must never become a catchable PostScript error.
            reason = "Inspection stopped: geometry check incomplete";
            truncated = true;
            return true;
        }
    }

    // Never call equals on user-controlled composite graphs, which may be cyclic.
    private static boolean sameBinding(Object previous, Object current) {
        if (previous == current) return true;
        return (previous instanceof Number || previous instanceof Boolean ||
                previous instanceof Interpreter.Name || previous instanceof String ||
                previous instanceof PsNumbers.WholeReal) && previous.equals(current);
    }

    void snapshot(long local, long global, long limit, long localLimit, long globalLimit,
            long glyphBytes, long glyphLimit, long pathBytes, long pathLimit, GraphicsState graphics) {
        memory = new ExecutionProfile.Memory(local, global, peakVm, peakOffset, limit,
                localLimit, globalLimit, peakStack, glyphBytes, glyphLimit, pathBytes, pathLimit);
        graphicsJson = GraphicsSnapshot.json(graphics);
    }

    ExecutionProfile result(Interpreter.DebugFrame frame, List<DrawingTrace> traces) {
        var summary = new ArrayList<Line>(lines.size());
        lines.forEach((line, cost) -> summary.add(new Line(line, cost.offset, cost.hits,
                cost.work, cost.growth, cost.released, cost.nanos)));
        return new ExecutionProfile(frame, traces, memory, budget, work, summary, resources.entries(),
                truncated || resources.truncated(), reason, graphicsJson, elapsedNanos,
                totals(procedures), totals(operators), history.paths(), history.timeline(), history.truncated);
    }

    private static List<Hotspot> totals(LinkedHashMap<?,Counter> counters) {
        var totals = new ArrayList<Hotspot>(counters.size());
        for (var counter : counters.values()) totals.add(counter.summary());
        return totals;
    }
}
