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

    @Test void elapsedTimeIsPartitionedOnceAndIncludesNestedCalls() {
        String ps = "/sq {dup mul} bind def\n/twice {sq sq} def\n3 {2 twice pop} repeat";
        var result = run(ps);
        assertNull(result.frame().failure());
        assertEquals(vm.debug(ps, LIMIT, -1).remaining(), result.frame().remaining());
        assertEquals(result.work(), result.lines().stream().mapToInt(Line::work).sum());
        assertEquals(result.elapsedNanos(), result.lines().stream().mapToLong(Line::elapsedNanos).sum());
        assertTrue(result.lines().stream().allMatch(line -> line.elapsedNanos() >= 0));
        var procedures = result.procedures();
        assertEquals(3, procedures.size());
        var loop = procedures.getFirst();
        var twice = procedures.get(1);
        var sq = procedures.getLast();
        assertEquals("repeat", loop.name());
        assertEquals(3, loop.calls());
        assertEquals("twice", twice.name());
        assertEquals(3, twice.calls());
        assertEquals("sq", sq.name());
        assertEquals(6, sq.calls());
        assertEquals(ps.indexOf("dup"), sq.offset());
        assertEquals(12, sq.selfWork());
        assertEquals(sq.selfWork(), sq.inclusiveWork());
        assertEquals(twice.selfWork() + sq.inclusiveWork(), twice.inclusiveWork());
        assertEquals(twice.selfNanos() + sq.inclusiveNanos(), twice.inclusiveNanos());
        var repeat = result.operators().stream().filter(op -> op.name().equals("repeat")).findFirst().orElseThrow();
        assertEquals(1, repeat.calls());
        assertEquals(4, repeat.selfWork());
        assertEquals(repeat.selfNanos() + loop.inclusiveNanos(), repeat.inclusiveNanos());
        assertEquals(6, result.operators().stream().filter(op -> op.name().equals("mul")).findFirst().orElseThrow().calls());
        assertThrows(UnsupportedOperationException.class, procedures::clear);
    }

    @Test void partialAndFaultedProfilesCloseActiveCallsWithoutChargingTheStop() {
        String ps = "/sq {dup mul} def /outer {3 sq} def outer";
        var result = stop(ps, Trigger.OPERATOR, "mul", 0);
        assertTrue(result.frame().hit());
        assertEquals(result.work(), result.lines().stream().mapToInt(Line::work).sum());
        assertEquals(result.elapsedNanos(), result.lines().getFirst().elapsedNanos());
        assertTrue(result.operators().stream().noneMatch(entry -> entry.name().equals("mul")));
        assertEquals(1, result.procedures().getLast().selfWork());
        assertEquals(3, result.procedures().getFirst().inclusiveWork());
        var failed = run("/oops {pop} def oops");
        assertNotNull(failed.frame().failure());
        assertEquals(1, failed.procedures().getFirst().selfWork());
        assertEquals(failed.work(), failed.lines().getFirst().work());
        assertEquals(0, run("").elapsedNanos());
    }

    @Test void boundedProcedureTableRetainsWorkAndReportsTruncation() {
        var result = run("true {1 pop} if\n".repeat(525));
        assertTrue(result.truncated());
        assertEquals(513, result.procedures().size());
        assertEquals(13, result.procedures().getLast().calls());
        assertEquals(result.work(), result.lines().stream().mapToInt(Line::work).sum());
    }

    @Test void recursionAndEmptyBodiesKeepTheCallerAndGlobalBudget() {
        var result = run("/countdown {dup 0 gt {1 sub countdown} if} def\n3 countdown pop\n4 {} repeat");
        assertNull(result.frame().failure());
        var recursive = result.procedures().getFirst();
        assertEquals("countdown", recursive.name());
        assertEquals(4, recursive.calls());
        assertTrue(recursive.inclusiveWork() > recursive.selfWork());
        assertEquals(4, result.procedures().getLast().calls());
        assertEquals(0, result.procedures().getLast().selfWork());
        assertEquals(result.work(), result.lines().stream().mapToInt(Line::work).sum());
        var limited = new Interpreter(100).profile("{} loop", 200, 0, Set.of(), false, Condition.NONE);
        assertNotNull(limited.frame().failure());
        assertEquals(100, limited.lines().getFirst().work());
    }

    @Test void pageConditionCountsActualOutputIncludingCopiesWithoutDsc() {
        String ps = "0 0 3 3 rectfill copypage 0 0 4 4 rectstroke showpage 42";
        var first = stop(ps, Trigger.PAGE, "1", 0);
        assertTrue(first.frame().hit());
        assertEquals(1, first.drawings().size());
        var second = stop(ps, Trigger.PAGE, "2", first.frame().step() + 1);
        assertEquals("Emitted page 2", second.reason());
        assertEquals("42", second.frame().next());
        assertEquals(2, second.drawings().size());
        assertFalse(stop(ps, Trigger.PAGE, "2", second.frame().step() + 1).frame().hit());
        assertTrue(stop("<< /NumCopies 3 >> setpagedevice showpage", Trigger.PAGE, "2", 0).frame().hit());
        assertFalse(stop("nulldevice showpage", Trigger.PAGE, "1", 0).frame().hit());
        assertFalse(stop("%%Page: 1 1\n1 2 3 4 rectfill", Trigger.PAGE, "1", 0).frame().hit());
        assertThrows(IllegalArgumentException.class, () -> new Condition(Trigger.PAGE, "0"));
    }

    @Test void pointConditionRespectsClipAndVisitsNewPaintOnly() {
        String ps = "gsave 0 0 2 2 rectclip 0 0 100 100 rectfill grestore "
                + "10 20 translate 0 0 4 4 rectfill 55 pop showpage 10 20 4 4 rectfill";
        var first = stop(ps, Trigger.POINT, "11,21", 0);
        assertEquals("Painted point 11,21", first.reason());
        assertEquals("55", first.frame().next());
        assertEquals(2, first.drawings().size());
        var second = vm.profile(ps, LIMIT, first.frame().step() + 1, Set.of(), false,
                new Condition(Trigger.POINT, "11,21"));
        assertTrue(second.frame().hit());
        assertTrue(second.frame().next().isEmpty());
        assertTrue(second.drawings().isEmpty());
        assertEquals(1, second.frame().page().drawings().size());
        assertEquals(vm.debug(ps, LIMIT, -1).remaining(), second.frame().remaining());
        assertFalse(stop(ps, Trigger.POINT, "99,99", 0).frame().hit());
        String line = "0 setlinewidth 0 0 moveto 20 0 lineto stroke";
        assertFalse(stop(line, Trigger.POINT, "10,.75", 0).frame().hit());
        assertTrue(stop(line, Trigger.POINT, "10,.75,2", 0).frame().hit());
    }

    @Test void sampledRegionCoversCellCentersAndRejectsBadCoordinates() {
        String ps = "0 0 1 1 rectfill 9 9 2 2 rectfill 42";
        var hit = stop(ps, Trigger.REGION, "0,0,100,100", 0);
        assertTrue(hit.frame().hit());
        assertEquals("42", hit.frame().next());
        assertEquals(2, hit.drawings().size());
        assertFalse(stop(ps, Trigger.REGION, "-10,-10,5,5", 0).frame().hit());
        for (String invalid : Set.of("0", "1,", "1,2,-1", "NaN,1", "2,Infinity", "0,0,1,1"))
            assertThrows(IllegalArgumentException.class, () -> new Condition(Trigger.POINT, invalid));
        for (String invalid : Set.of("0,0", "0,0,1,0", "0,0,1,1,-1", "1e308,0,1e308,1"))
            assertThrows(IllegalArgumentException.class, () -> new Condition(Trigger.REGION, invalid));
    }
}
