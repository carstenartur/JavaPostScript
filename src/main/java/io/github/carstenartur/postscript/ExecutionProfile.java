package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Objects;

/**
 * Immutable observations of a single opt-in replay. Costs are interpreter
 * budget units. VM units are logical charges, independent of host heap size.
 * A line's offset points to its first executed token in the original source.
 * Line zero and offset -1 denote generated code or the overflow bucket.
 */
public record ExecutionProfile(Interpreter.DebugFrame frame, List<DrawingTrace> drawings,
        Memory memory, int budget, int work, List<Line> lines, List<Resource> resources,
        boolean truncated, String reason, String graphicsJson) {
    public ExecutionProfile {
        drawings = List.copyOf(drawings);
        lines = List.copyOf(lines);
        resources = List.copyOf(resources);
    }

    /** Values sampled between instructions, including the final boundary. */
    public record Memory(long localVm, long globalVm, long peakVm, int peakOffset,
            long vmLimit, long localLimit, long globalLimit, int peakStack,
            long glyphBytes, long glyphLimit, long pathBytes, long pathLimit) {}

    /** Growth and release sum positive and negative changes separately. */
    public record Line(int line, int offset, int hits, int work, long growth, long released) {}

    /** A resource operation grouped by category, request and resolution. */
    public record Resource(String kind, String name, String resolved, int offset, int count) {}

    public enum Trigger { NONE, VM, VARIABLE, OPERATOR, DRAWINGS }

    /** Numeric conditions trigger on an upward crossing. Operators stop
     * before execution. Variables watch binding changes, not array contents. */
    public record Condition(Trigger trigger, String argument) {
        public static final Condition NONE = new Condition(Trigger.NONE, "");

        public Condition {
            Objects.requireNonNull(trigger);
            Objects.requireNonNull(argument);
            if (argument.length() > 128 || (trigger != Trigger.NONE && argument.isBlank()))
                throw new IllegalArgumentException("Invalid breakpoint argument");
            if ((trigger == Trigger.VM || trigger == Trigger.DRAWINGS) && Long.parseLong(argument) <= 0)
                throw new IllegalArgumentException("Use a positive breakpoint threshold");
            if (trigger == Trigger.OPERATOR && !Interpreter.registeredNames().contains(argument))
                throw new IllegalArgumentException("Unknown breakpoint operator");
        }
    }
}
