package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

import io.github.carstenartur.postscript.ExecutionProfile.Condition;
import io.github.carstenartur.postscript.ExecutionProfile.Line;
import io.github.carstenartur.postscript.Interpreter.Opcode;

/** Per-replay accounting. No additional interpreter ticks or operator hooks.
 * Sample before the next instruction so a pause never charges that token.
 * The final sample also accounts for the last instruction and faults. */
final class ProfileCollector {
    private static final int MAX_LINES = 4096;
    private static final class Cost {
        final int offset;
        int hits, work;
        long growth, released;
        Cost(int offset) { this.offset = offset; }
    }

    final ResourceUsage resources;
    final Condition condition;
    private final int budget;
    private final int[] starts;
    private final LinkedHashMap<Integer,Cost> lines = new LinkedHashMap<>();
    private final long threshold;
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
            case VM, DRAWINGS -> Long.parseLong(condition.argument());
            default -> 0;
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

    void start(int offset) {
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
    }

    boolean boundary(int remaining, long vm, int stack, int drawings,
                     Opcode next, Object watched, boolean enabled) {
        int used = budget - Math.max(remaining, 0);
        if (active != null) {
            active.work += used - work;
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
            case VARIABLE -> active != null && !sameBinding(previousValue, watched);
        };
        if (hit) reason = switch (condition.trigger()) {
            case OPERATOR -> "Before " + condition.argument();
            case VM -> "VM reached " + vm + " units";
            case DRAWINGS -> "Page reached " + drawings + " drawings";
            case VARIABLE -> "/" + condition.argument() + " changed";
            case NONE -> "";
        };
        previousVm = vm;
        previousDrawings = drawings;
        previousValue = watched;
        work = used;
        active = null;
        return hit;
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
                cost.work, cost.growth, cost.released)));
        return new ExecutionProfile(frame, traces, memory, budget, work, summary, resources.entries(),
                truncated || resources.truncated(), reason, graphicsJson);
    }
}
