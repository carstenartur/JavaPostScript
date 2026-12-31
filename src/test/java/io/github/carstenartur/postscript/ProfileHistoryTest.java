package io.github.carstenartur.postscript;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProfileHistoryTest {
    @Test void reusedNestedPathsPartitionTheReplay() {
        var vm=new Interpreter(100000);
        String code="/drop { pop } def /twice { 7 drop 9 drop } def twice twice";
        var profile=vm.profile(code,100000,0,Set.of(),false,ExecutionProfile.Condition.NONE);
        assertNull(profile.frame().failure());
        assertFalse(profile.pathsTruncated());
        assertEquals(3,profile.paths().size());
        assertEquals(1,profile.paths().get(2).parent());
        assertEquals("drop",profile.procedures().get(profile.paths().get(2).procedure()).name());
        assertEquals(profile.work(),profile.paths().stream().mapToInt(ExecutionProfile.CallPath::selfWork).sum());
        assertEquals(profile.elapsedNanos(),profile.paths().stream().mapToLong(ExecutionProfile.CallPath::selfNanos).sum());
        assertEquals(vm.debug(code,100000,-1).remaining(),profile.frame().remaining());
    }

    @Test void recordVmAtInstructionBoundariesIncludingRestore() {
        var vm=new Interpreter(100000);
        var profile=vm.profile("save 1000 array pop restore",100000,0,Set.of(),false,
                ExecutionProfile.Condition.NONE);
        assertEquals(8032,profile.timeline().stream().mapToLong(ExecutionProfile.VmSample::vm).max().orElseThrow());
        assertEquals(0,profile.timeline().getLast().vm());
        assertEquals(profile.work(),profile.timeline().getLast().work());
    }

    @Test void boundedHistoryPreservesEdgesAndFoldsDeepRecursion() {
        var history=new ProfileHistory();
        var parent=history.root;
        for (int i=0;i<80;i++) {
            parent=history.enter(parent,0);
            parent.charge(1,2);
        }
        assertTrue(history.truncated);
        assertEquals(49,history.paths().size());
        assertEquals(80,history.paths().stream().mapToInt(ExecutionProfile.CallPath::selfWork).sum());
        for (int i=0;i<10_000;i++) history.sample(i,i*8L,i);
        var samples=history.timeline();
        assertTrue(samples.size()<=513);
        assertEquals(0,samples.getFirst().work());
        assertEquals(9999,samples.getLast().work());
        for (int i=1;i<samples.size();i++) assertTrue(samples.get(i).work()>samples.get(i-1).work());
    }
}
