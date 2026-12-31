package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Objects;

/**
 * Immutable observations of a single opt-in replay. Costs are interpreter
 * budget units. VM units are logical charges, independent of host heap size.
 * Timing uses elapsed replay time, including instrumentation and interpreter
 * overhead. The clock resolution varies by host.
 * A line's offset points to its first executed token in the original source.
 * Line zero and offset -1 denote generated code or the overflow bucket.
 */
public record ExecutionProfile(Interpreter.DebugFrame frame, List<DrawingTrace> drawings,
        Memory memory, int budget, int work, List<Line> lines, List<Resource> resources,
        boolean truncated, String reason, String graphicsJson, long elapsedNanos,
        List<Hotspot> procedures, List<Hotspot> operators,
        List<CallPath> paths, List<VmSample> timeline, boolean pathsTruncated) {
    public ExecutionProfile {
        drawings = List.copyOf(drawings);
        lines = List.copyOf(lines);
        resources = List.copyOf(resources);
        procedures = List.copyOf(procedures);
        operators = List.copyOf(operators);
        paths = List.copyOf(paths);
        timeline = List.copyOf(timeline);
    }

    /** Parent and procedure are zero-based indices. The top-level frame uses -1 for both. */
    public record CallPath(int parent, int procedure, int selfWork, long selfNanos) {}
    /** Logical VM usage at a sampled instruction boundary, indexed by cumulative work. */
    public record VmSample(int work, long vm, int offset) {}

    public ExecutionProfile(Interpreter.DebugFrame frame, List<DrawingTrace> drawings,
            Memory memory, int budget, int work, List<Line> lines, List<Resource> resources,
            boolean truncated, String reason, String graphicsJson, long elapsedNanos,
            List<Hotspot> procedures, List<Hotspot> operators) {
        this(frame, drawings, memory, budget, work, lines, resources, truncated, reason, graphicsJson,
                elapsedNanos, procedures, operators, List.of(), List.of(), false);
    }

    public ExecutionProfile(Interpreter.DebugFrame frame, List<DrawingTrace> drawings,
            Memory memory, int budget, int work, List<Line> lines, List<Resource> resources,
            boolean truncated, String reason, String graphicsJson) {
        this(frame, drawings, memory, budget, work, lines, resources, truncated, reason, graphicsJson,
                0, List.of(), List.of());
    }

    /** Values sampled between instructions, including the final boundary. */
    public record Memory(long localVm, long globalVm, long peakVm, int peakOffset,
            long vmLimit, long localLimit, long globalLimit, int peakStack,
            long glyphBytes, long glyphLimit, long pathBytes, long pathLimit) {}

    /** Growth and release sum positive and negative changes separately. */
    public record Line(int line, int offset, int hits, int work, long growth, long released, long elapsedNanos) {
        public Line(int line, int offset, int hits, int work, long growth, long released) {
            this(line, offset, hits, work, growth, released, 0);
        }
    }

    /** Self excludes nested procedure bodies. Inclusive values overlap for
     * nested calls and recursion. Procedure offsets identify the first body
     * token, operator offsets identify the first invocation. */
    public record Hotspot(String name, int offset, int calls, int selfWork, long inclusiveWork,
            long selfNanos, long inclusiveNanos) {}

    /** A resource operation grouped by category, request and resolution. */
    public record Resource(String kind, String name, String resolved, int offset, int count) {}

    public enum Trigger { NONE, VM, VARIABLE, OPERATOR, DRAWINGS, PAGE, POINT, REGION }

    /** Numeric conditions trigger on an upward crossing. Operators stop
     * before execution. Variables watch binding changes, not array contents.
     * PAGE counts explicit output pages including copies. POINT takes x,y
     * and REGION takes x,y,width,height in page points. Both accept a final
     * optional units-per-pixel value for hairlines. REGION tests the centers
     * of a 5 by 5 grid. Painting stops are after the drawing instruction. */
    public record Condition(Trigger trigger, String argument) {
        public static final Condition NONE = new Condition(Trigger.NONE, "");

        public Condition {
            Objects.requireNonNull(trigger);
            Objects.requireNonNull(argument);
            if (argument.length() > 128 || (trigger != Trigger.NONE && argument.isBlank()))
                throw new IllegalArgumentException("Invalid breakpoint argument");
            if ((trigger == Trigger.VM || trigger == Trigger.DRAWINGS || trigger == Trigger.PAGE)
                    && Long.parseLong(argument) <= 0)
                throw new IllegalArgumentException("Use a positive breakpoint threshold");
            if (trigger == Trigger.POINT || trigger == Trigger.REGION)
                DrawingHitTester.Probe.parse(argument, trigger == Trigger.REGION);
            if (trigger == Trigger.OPERATOR && !Interpreter.registeredNames().contains(argument))
                throw new IllegalArgumentException("Unknown breakpoint operator");
        }
    }
}
