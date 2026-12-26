package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BindTraversalTest {
    private final Interpreter vm=new Interpreter(10000);

    @Test void singleCommandHonorsBindingRestoreAndRedefinition(){
        String source="/p {add} def save /p load bind pop 3 2 p exch restore /add {sub} def 3 2 p";
        assertEquals(List.of(5d,1d),vm.execute(source));
    }

    @Test void nestedBindingKeepsVariableNamesDynamic(){
        assertEquals(List.of(7d),vm.execute("/x 1 def /p {x {add} exec} bind def /add {sub} def /x 4 def 3 p"));
    }

    @Test void selfReferentialProcedureTerminates(){
        assertEquals(List.of(1d),vm.execute("/p {0} def /p load dup 0 2 index put bind length"));
    }

    @Test void readOnlyProcedureRetainsDynamicCommands(){
        assertEquals(List.of(3d),vm.execute("/p {add} readonly bind def /add {sub} def 5 2 p"));
    }

    @Test void flatBodyWithoutOperatorsStillResolvesNamesAtExecution(){
        assertEquals(List.of(8d,2d),vm.execute("/p {x 2} bind def /x 8 def p"));
    }
}
