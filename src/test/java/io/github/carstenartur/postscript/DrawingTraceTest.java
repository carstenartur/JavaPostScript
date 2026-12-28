package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DrawingTraceTest {
    private final Interpreter vm = new Interpreter(100_000);

    private Interpreter.Inspection inspect(String source) {
        var result = vm.inspect(source, Integer.MAX_VALUE, 0, Set.of());
        assertNull(result.frame().failure(), result.frame().failure());
        assertEquals(result.frame().page().drawings().size(), result.drawings().size());
        return result;
    }

    @Test void boundProcedureHasSeparateOccurrencesAndStableLoopCaller() {
        String source = "/box { 1 2 3 4 rectfill } bind def 2 { box } repeat";
        var result = inspect(source);
        var basic = vm.debug(source, Integer.MAX_VALUE, -1);
        assertEquals(basic.page(), result.frame().page());
        assertEquals(basic.remaining(), result.frame().remaining());
        assertEquals(2, result.drawings().size());
        for (int i = 0; i < 2; i++) {
            var trace = result.drawings().get(i);
            assertEquals(source.indexOf("rectfill"), trace.offset());
            assertEquals("rectfill", trace.operator());
            assertEquals(i + 1, trace.occurrence());
            assertEquals(trace.step() + 1, trace.afterStep());
            assertEquals(2, trace.calls().size());
            assertEquals(source.indexOf("repeat"), trace.calls().getFirst().offset());
            assertEquals(source.lastIndexOf("box"), trace.calls().getLast().offset());
            assertEquals(i, vm.debug(source, trace.step(), -1).page().drawings().size());
            assertEquals(i + 1, vm.debug(source, trace.afterStep(), -1).page().drawings().size());
        }
        assertThrows(UnsupportedOperationException.class, () -> result.drawings().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.drawings().getFirst().calls().clear());
    }

    @Test void pathContributorsSurviveRestoreWithoutLeakingIntoRectangles() {
        String source = "2 4 moveto 10 5 lineto 3 9 lineto closepath "
                + "gsave fill grestore 0 0 4 4 rectfill stroke";
        var traces = inspect(source).drawings();
        var offsets = List.of(source.indexOf("moveto"), source.indexOf("lineto"),
                source.lastIndexOf("lineto"), source.indexOf("closepath"));
        assertEquals(offsets, traces.get(0).pathOffsets());
        assertTrue(traces.get(1).pathOffsets().isEmpty());
        assertEquals(offsets, traces.get(2).pathOffsets());
        assertThrows(UnsupportedOperationException.class, () -> traces.getFirst().pathOffsets().clear());
    }

    @Test void styleReferencesReflectEffectiveState() {
        String source = "2 setlinewidth 3 4 translate 1 setgray gsave 0 setgray "
                + "0 0 5 5 rectfill grestore 0 0 5 5 rectstroke";
        var origins = inspect(source).drawings();
        assertEquals(List.of(source.lastIndexOf("setgray"), source.indexOf("translate")),
                origins.getFirst().styleOffsets());
        assertEquals(List.of(source.indexOf("setgray"), source.indexOf("setlinewidth"),
                source.indexOf("translate")), origins.getLast().styleOffsets());
    }

    @Test void onlyEmissionsOnTheVisiblePageHaveEntries() {
        String first = "0 0 3 3 rectfill copypage 0 0 2 2 rectstroke showpage ";
        assertEquals(2, inspect(first).drawings().size());
        String second = first + "fill 0 0 4 4 rectstroke ";
        var current = inspect(second).drawings();
        assertEquals(1, current.size());
        assertEquals(second.lastIndexOf("rectstroke"), current.getFirst().offset());
        assertEquals(2, inspect(second + "erasepage").drawings().size());
        assertTrue(inspect("1 2 3 4 rectfill erasepage").drawings().isEmpty());
        assertTrue(inspect("nulldevice 1 2 3 4 rectfill").drawings().isEmpty());
    }

    @Test void imageDataCallbackDoesNotStealThePaintingInstruction() {
        String source = "1 1 8 [1 0 0 -1 0 1] { <ff> } image 1 2 add";
        var trace = inspect(source).drawings().getFirst();
        assertEquals(source.indexOf("image"), trace.offset());
        assertTrue(trace.calls().isEmpty());
        assertTrue(trace.afterStep() > trace.step() + 1);
        assertEquals(1, vm.debug(source, trace.afterStep(), -1).page().drawings().size());
    }

    @Test void executableStringHasNoFalseEditorOffsetAndRetainsCaller() {
        String source = "(0 0 3 3 rectfill) cvx exec 2 3 4 5 rectstroke";
        var traces = inspect(source).drawings();
        assertEquals(-1, traces.getFirst().offset());
        assertEquals(source.indexOf("exec"), traces.getFirst().calls().getLast().offset());
        assertEquals(source.indexOf("rectstroke"), traces.getLast().offset());
        assertTrue(traces.getLast().calls().isEmpty());
    }

    @Test void breakpointsAndFaultsRetainOnlyPriorDrawings() {
        String source = "0 0 2 2 rectfill 0 0 3 3 rectstroke pop";
        var paused = vm.inspect(source, Integer.MAX_VALUE, 0, Set.of(source.indexOf("rectstroke")));
        assertTrue(paused.frame().hit());
        assertEquals(1, paused.drawings().size());
        var failed = vm.inspect(source, Integer.MAX_VALUE, 0, Set.of());
        assertNotNull(failed.frame().failure());
        assertEquals(2, failed.drawings().size());
    }
}
