package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VmManagementTest {
    private final Interpreter vm=new Interpreter(100000);

    @Test void selectedSpaceControlsUsageAndCeiling(){
        String used=" vmstatus pop exch pop ";
        String maximum=" vmstatus exch pop exch pop ";
        assertEquals(List.of(50000d,30000d),vm.execute(
                "<< /MaxLocalVM 50000 /MaxGlobalVM 30000 >> setuserparams "+
                maximum+"true setglobal "+maximum));
        assertEquals(List.of(0d,112d),vm.execute(
                used+"true setglobal 10 array pop false setglobal "+used+"sub true setglobal "+used));
    }

    @Test void sharedBudgetConstrainsTheSelectedMaximum(){
        String maximum=" vmstatus exch pop exch pop ";
        assertEquals(List.of(112d),vm.execute(
                maximum+"true setglobal 10 array pop false setglobal "+maximum+"sub"));
    }

    @Test void explicitCollectionCannotResetTheHostBudget(){
        assertThrows(IllegalArgumentException.class,()->vm.execute(
                "<< /MaxLocalVM 4096 >> setuserparams 2500 string pop 2 vmreclaim 2500 string pop"));
    }

    @Test void pressureDoesNotChangeBindings(){
        assertEquals(List.of(3d,7d,3d),vm.execute(
                "0 setvmthreshold /x 3 def x save /x 7 def 8 array pop x exch restore x"));
    }
}
