package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM §§3.3.2 and 8.2, including errors raised while generating loop operands. */
class BranchAndLoopSemanticsTest {
    private static void both(int level,String source,Object... expected) {
        var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.of(level));
        assertEquals(List.of(expected),vm.executeObjects(source),source);
        assertEquals(List.of(expected),vm.executeStreaming(source),source);
    }

    @Test void overflowSavesTheStackAtTheFailingCounterPush() {
        for(int level=2;level<=3;level++){
            both(level,"""
                    << /MaxOpStack 8 >> setuserparams
                    { 42 1 1 8 {} for } stopped {
                        dup length 8 eq exch dup 0 get 42 eq exch 7 get 7 eq and and
                        $error /command get /for load eq and $error /errorname get /stackoverflow eq and
                    } { clear false } ifelse
                    """,true);
            both(level,"""
                    << /MaxOpStack 8 >> setuserparams
                    errordict /stackoverflow { /for load eq exch dup length exch 7 get } put
                    { 10.0 -1 0 {} for } stopped
                    """,true,8d,3d,false);
        }
    }

    @Test void pastTheBoundTheNextValueDoesNotNeedToBeRepresentable() {
        for(int level=1;level<=3;level++){
            both(level,"1e308 1e308 1e308 {} for -1e308 -1e308 -1e308 {} for",1e308,-1e308);
            both(level,"2147483646 1 2147483647 {} for -2147483647 -1 -2147483648 {} for",
                    2147483646d,2147483647d,-2147483647d,-2147483648d);
        }
    }

    @Test void nonterminatingProceduresCannotBypassTheHostBudget() {
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(300).withLanguageLevel(LanguageLevel.of(level));
            for(String loop:List.of("1 0 2 { pop } for","1e30 1 1e30 { pop } for","2147483647 {} repeat","{} loop")){
                String source="{ "+loop+" } stopped";
                var compiled=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(source));
                var streamed=assertThrows(IllegalArgumentException.class,()->vm.executeStreaming(source));
                assertTrue(compiled.getMessage().contains("execution limit"),compiled::getMessage);
                assertTrue(streamed.getMessage().contains("execution limit"),streamed::getMessage);
            }
        }
    }

    @Test void conditionsValidateBothProceduresBeforeDispatch() {
        for(int level=1;level<=3;level++){
            both(level,"""
                    /seen false def
                    { false {} noaccess { /seen true def } ifelse } stopped
                    { clear $error /ostack get dup length 3 eq exch 1 get rcheck not and }
                    { clear false } ifelse seen
                    """,true,false);
        }
    }
}
