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
        assertEquals(second, vm.debug(source, second.step(), -1));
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

    @Test void limitsAndFaults() {
        assertTrue(vm.debug("1 add", 50, -1).failure().contains("stackunderflow"));
        assertTrue(new Interpreter(200).debug("{} loop", 100000, -1).failure().contains("limit"));
        assertEquals(16, vm.debug("25 {1} repeat", 1000, -1).stack().size());
        assertEquals(List.of("<restricted>"), vm.debug("(private) noaccess", 10, -1).stack());
        assertThrows(IllegalArgumentException.class, () -> vm.debug("1", -1, -1));
    }
}
