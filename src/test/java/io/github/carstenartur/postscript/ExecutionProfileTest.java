package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.ExecutionProfile.Condition;
import io.github.carstenartur.postscript.ExecutionProfile.Line;
import io.github.carstenartur.postscript.ExecutionProfile.Trigger;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExecutionProfileTest {
    private static final int LIMIT = 100000;
    private final Interpreter vm = new Interpreter(LIMIT);

    private ExecutionProfile run(String source) {
        return vm.profile(source, LIMIT, 0, Set.of(), false, Condition.NONE);
    }

    private ExecutionProfile stop(String source, Trigger kind, String argument, int resume) {
        return vm.profile(source, LIMIT, resume, Set.of(), true, new Condition(kind, argument));
    }

    @Test void chargesEachInstructionOnceAndRestoresLocalVm() {
        String source = "save\r\n1000 array pop\rrestore";
        var profile = run(source);
        var normal = vm.debug(source, LIMIT, -1);
        assertNull(profile.frame().failure());
        assertEquals(normal.remaining(), profile.frame().remaining());
        assertEquals(LIMIT - normal.remaining(), profile.work());
        assertEquals(profile.work(), profile.lines().stream().mapToInt(Line::work).sum());
        assertEquals(normal.step(), profile.lines().stream().mapToInt(Line::hits).sum());
        assertEquals(8032, profile.memory().peakVm());
        assertEquals(source.indexOf("array"), profile.memory().peakOffset());
        assertEquals(0, profile.memory().localVm());
        assertEquals(2, profile.memory().peakStack());
        assertEquals(3, profile.lines().size());
        var line = profile.lines().get(1);
        assertEquals(2, line.line());
        assertEquals(3, line.hits());
        assertEquals(8032, line.growth());
        assertEquals(8032, profile.lines().get(2).released());
        assertTrue(profile.drawings().isEmpty());
    }

    @Test void distinguishesGlobalVmAndEndsOnTheLastInstruction() {
        var result = run("true setglobal 10 string");
        assertNull(result.frame().failure());
        assertEquals(42, result.memory().globalVm());
        assertEquals(0, result.memory().localVm());
        assertEquals(42, result.lines().getFirst().growth());
        assertEquals(result.work(), result.lines().getFirst().work());
        assertEquals(0, run("").memory().peakVm());
        assertEquals(0, run("").work());
    }

    @Test void lookupReportsTheActualFontAndIgnoresUnexecutedCode() {
        String ps = "false { /NoSuchFont findfont } if\n/GaramondNo8-Reg 18 selectfont\n"
                + "/Identity-H /CMap findresource pop /CIDInit /ProcSet findresource pop";
        var profile = run(ps);
        assertNull(profile.frame().failure());
        var font = profile.resources().getFirst();
        assertEquals("Font", font.kind());
        assertEquals("GaramondNo8-Reg", font.name());
        assertEquals("Times-Roman", font.resolved());
        assertEquals(ps.indexOf("selectfont"), font.offset());
        assertEquals("CMap", profile.resources().get(1).kind());
        assertEquals("ProcSet", profile.resources().get(2).kind());
        assertEquals(3, profile.resources().size());
        var failed = run("/NoSuchFont findfont");
        assertNotNull(failed.frame().failure());
        assertEquals("(unresolved)", failed.resources().getFirst().resolved());
        assertEquals(failed.work(), failed.lines().getFirst().work());
    }

    @Test void capturesFontResultsBeforeStoppedChangesTheStack() {
        var result = run("{ /Fixed findfont } stopped clear { /Missing 12 selectfont } stopped");
        assertNull(result.frame().failure());
        assertEquals("Courier", result.resources().getFirst().resolved());
        assertEquals("(unresolved)", result.resources().getLast().resolved());
    }

    @Test void recordsImagesAndPatternSelectionWithoutChangingOutput() {
        String ps = "2 { 2 1 true [2 0 0 -1 0 1] <80> imagemask } repeat\n"
                + "<< /PatternName /Grid /PatternType 1 /PaintType 1 /TilingType 1 /BBox [0 0 8 8] "
                + "/XStep 8 /YStep 8 /PaintProc {pop} >> matrix makepattern /p exch def "
                + "/Pattern setcolorspace p setpattern";
        var result = run(ps);
        assertNull(result.frame().failure());
        assertEquals("imagemask 2 × 1", result.resources().getFirst().name());
        assertEquals(2, result.resources().getFirst().count());
        assertEquals("Pattern", result.resources().getLast().kind());
        assertEquals("Grid", result.resources().getLast().name());
        assertEquals(vm.debug(ps, LIMIT, -1).remaining(), result.frame().remaining());
    }

    @Test void boundOperatorsAndPartialTracesStayAligned() {
        String source = "/box { 1 2 3 4 rectfill } bind def 3 { box } repeat";
        var first = stop(source, Trigger.OPERATOR, "rectfill", 0);
        assertTrue(first.frame().hit());
        assertEquals("rectfill", first.frame().next());
        assertTrue(first.drawings().isEmpty());
        assertEquals(first.frame().step(), first.lines().getFirst().hits());
        var second = stop(source, Trigger.OPERATOR, "rectfill", first.frame().step() + 1);
        assertEquals(1, second.drawings().size());
        assertEquals(second.frame().page(), vm.inspect(source, second.frame().step(), 0, Set.of()).frame().page());
        assertEquals(second.work(), second.lines().getFirst().work());
        var count = stop(source + " 42", Trigger.DRAWINGS, "2", 0);
        assertTrue(count.frame().hit());
        assertEquals(2, count.drawings().size());
        assertEquals("Page reached 2 drawings", count.reason());
        assertFalse(stop("/rectfill {42} def rectfill", Trigger.OPERATOR, "rectfill", 0).frame().hit());
    }

    @Test void thresholdsWatchTransitionsAndResumeWithoutRepeating() {
        String source = "save 1000 array pop restore 1000 array pop";
        var first = stop(source, Trigger.VM, "8000", 0);
        assertEquals("pop", first.frame().next());
        assertEquals(8032, first.memory().localVm());
        var next = stop(source, Trigger.VM, "8000", first.frame().step() + 1);
        assertEquals(source.lastIndexOf("pop"), next.frame().offset());
        String watch = "/x 1 def /x 1 def /x 2 def x";
        var changed = stop(watch, Trigger.VARIABLE, "x", 0);
        assertEquals("/x changed", changed.reason());
        assertEquals(watch.indexOf("/x", 1), changed.frame().offset());
        assertEquals(watch.lastIndexOf('x'), stop(watch, Trigger.VARIABLE, "x", changed.frame().step()+1).frame().offset());
        var last = stop("/x 1 def", Trigger.VARIABLE, "x", 0);
        assertTrue(last.frame().hit());
        assertEquals("", last.frame().next());
        assertFalse(stop("/x 1 def", Trigger.VARIABLE, "x", last.frame().step()+1).frame().hit());
        assertTrue(stop("1000 array", Trigger.VM, "8000", 0).frame().hit());
        assertThrows(IllegalArgumentException.class, () -> new Condition(Trigger.VM, "0"));
        assertThrows(IllegalArgumentException.class, () -> new Condition(Trigger.OPERATOR, "unknownOperator"));
    }

    @Test void limitsKeepGlobalTotalsAndExposeTruncation() {
        var profile = run("1 pop\n".repeat(4200));
        assertNull(profile.frame().failure());
        assertTrue(profile.truncated());
        assertEquals(4097, profile.lines().size());
        assertEquals(profile.work(), profile.lines().stream().mapToInt(Line::work).sum());
        assertEquals(8400, profile.lines().stream().mapToInt(Line::hits).sum());
        assertThrows(UnsupportedOperationException.class, () -> profile.lines().clear());
    }
}
