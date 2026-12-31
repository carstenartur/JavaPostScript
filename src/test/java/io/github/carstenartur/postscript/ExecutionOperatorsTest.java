package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExecutionOperatorsTest {
    @Test void comparisonChargesOnlyInspectedBytes(){
        var interpreter=new Interpreter(2600);
        String setup="/a 1000 string def ";
        assertEquals(List.of(false),interpreter.executeObjects(setup+"a 0 1 put a 1000 string eq"));
        assertThrows(IllegalArgumentException.class,()->interpreter.executeObjects(setup+"a a eq a a ne a a eq"));
    }

    @Test void frameAccessAndOrderSurviveSnapshot(){
        assertEquals(List.of(true,false),new Interpreter(1000).executeObjects(
                "{{2 array execstack dup 0 get rcheck exch 1 get rcheck} executeonly exec} exec"));
    }

    @Test void globalSnapshotRejectsLocalFramesBeforeWriting(){
        assertEquals(List.of(true,true),new Interpreter(3000).executeObjects(
                "true setglobal /a 4 array def /outer {exec} def false setglobal "+
                "{a execstack} {outer} stopped {clear $error /errorname get /invalidaccess eq} {false} ifelse a 0 get null eq"));
    }
}
