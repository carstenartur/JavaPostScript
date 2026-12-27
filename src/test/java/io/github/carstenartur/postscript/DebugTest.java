package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DebugTest {
    private final Interpreter vm = new Interpreter(100000);

    @Test void boundProcedureAndRepeatedBreakpoint() {
        String source = "/sq {dup mul} bind def 2 {3 sq} repeat";
        int stop = source.indexOf("mul");
        var first = vm.debug(source, 0, stop);
        assertEquals("mul", first.next());
        assertEquals(2, first.procedures());
        assertEquals(List.of("3","3"), first.stack());
        var second = vm.debug(source, first.step()+1, stop);
        assertEquals(List.of("3","3","9"), second.stack());
        assertEquals(second, vm.debug(source, second.step(), second.step(), java.util.Set.of(stop)));
        var replay = vm.debug(source, second.step(), -1);
        assertFalse(replay.hit());
        assertEquals(second.stack(), replay.stack());
        assertEquals(second.calls(), replay.calls());
        assertEquals(second.scopes(), replay.scopes());
        assertEquals(List.of("9","9"), vm.debug(source, 100000, -1).stack());
    }

    @Test void previewMatchesNormalRenderingAndRemainsIsolated() {
        String source = "/x 10 def x 5 translate 3 setlinewidth 0 0 2 3 rectfill 2 5 add";
        var first = vm.debug(source, 0, -1);
        assertEquals("/x", first.next());
        assertTrue(first.stack().isEmpty());
        var done = vm.debug(source, 100000, -1);
        assertEquals(vm.renderStreaming(source), done.page());
        assertEquals(10, done.matrix().e());
        assertEquals(3, done.width());
        assertEquals(List.of("x = 10"), done.bindings());
        assertEquals(List.of("7"), done.stack());
        assertEquals(first, vm.debug(source, 0, -1));
    }

    @Test void inspectionPreservesFaultingProcedures() {
        var failed = vm.debug("/f { 1 add } def /g { f } def g", 100, -1);
        assertTrue(failed.failure().contains("stackunderflow"));
        assertEquals(List.of("g","f"), failed.calls().stream().map(Interpreter.DebugCall::name).toList());
        assertTrue(vm.debug("{1 add} stopped", 100, -1).calls().isEmpty());
    }

    @Test void limitsAndFaults() {
        assertTrue(vm.debug("1 add", 50, -1).failure().contains("stackunderflow"));
        assertTrue(new Interpreter(200).debug("{} loop", 100000, -1).failure().contains("limit"));
        assertEquals(16, vm.debug("25 {1} repeat", 1000, -1).stack().size());
        assertEquals(List.of("<restricted>"), vm.debug("(private) noaccess", 10, -1).stack());
        assertThrows(IllegalArgumentException.class, () -> vm.debug("1", -1, -1));
    }
    @Test void allDictionariesAndFramesAreInspectableAcrossBreakpoints() {
        var source = "20 dict begin 0 1 14 { dup 4 string cvs cvn exch def } for "
                + "/sq {dup mul} bind def 2 {3 sq} repeat end";
        int dup = source.indexOf("dup mul"), mul = source.indexOf("mul");
        var stops = java.util.Set.of(dup,mul);
        var first = vm.debug(source,100000,0,stops);
        assertTrue(first.hit());
        assertEquals(dup,first.offset());
        assertEquals(List.of("repeat","sq"),first.calls().stream().map(Interpreter.DebugCall::name).toList());
        assertEquals(4,first.scopes().size());
        assertEquals(16,first.scopes().getLast().entries().size());
        assertTrue(first.scopes().getFirst().entries().contains("add = add"));
        var next = vm.debug(source,100000,first.step()+1,stops);
        assertEquals(mul,next.offset());
        assertEquals(2,next.calls().getLast().index());
        var again = vm.debug(source,100000,next.step()+1,stops);
        assertEquals(dup,again.offset());
        assertEquals(List.of("3","9"),again.stack());
        assertFalse(vm.debug(source,1,0,stops).hit());
    }

    @Test void repeatedDictionaryAndMultiplePages() {
        var done = vm.debug("userdict begin 1 1 2 2 rectfill showpage 3 3 4 4 rectfill showpage",100000,-1);
        assertNull(done.failure());
        assertSame(done.scopes().get(2),done.scopes().get(3));
        assertEquals(vm.renderStreaming("3 3 4 4 rectfill"),done.page());
    }
}
