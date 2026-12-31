package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Original state transitions for PLRM §§4.2 and 8.2. */
class GraphicsParameterSemanticsTest {
    private static void both(int n,String program,Object... expected){
        var vm=new Interpreter(100_000).withLanguageLevel(LanguageLevel.of(n));
        assertEquals(List.of(expected),vm.executeObjects(program),program);
        assertEquals(List.of(expected),vm.executeStreaming(program),program);
    }

    @Test void errorLeavesThePreviousStateUsable(){
        for(int level=1;level<=3;level++){
            both(level,"""
                    2 setlinecap 1 setlinejoin 2 setmiterlimit [3 4] -2 setdash
                    {1.0 setlinecap} stopped clear {9 setlinejoin} stopped clear
                    {0 setmiterlimit} stopped clear {[1 -1] 8 setdash} stopped clear
                    currentlinecap currentlinejoin currentmiterlimit currentdash
                    """,2d,1d,2d,List.of(3d,4d),-2d);
            both(level,"""
                    /p [3 5] def p 2 setdash save [6] 4 setdash restore
                    currentdash type /realtype eq exch p eq
                    """,true,true);
        }
    }

    @Test void retainedDashCannotLeakThroughAnInaccessibleArrayOrGlobalState(){
        for(int level=2;level<=3;level++){
            for(String operation:List.of("[3] noaccess 1 setdash","{3} executeonly 0 setdash",
                    "true setglobal gstate")){
                both(level,"[2] 0 setdash { "+operation+
                        " } stopped { clear $error /errorname get /invalidaccess eq } { false } ifelse",true);
            }
            both(level,"true setglobal [3 5] 2 setdash false setglobal gstate [] 0 setdash setgstate currentdash pop gcheck",true);
        }
    }

    @Test void supportedGettersReportOperandOverflow(){
        for(String operator:List.of("currentlinewidth","currentmiterlimit","currentlinecap","currentlinejoin",
                "currentflat","currentdash","currentstrokeadjust","currentsmoothness")){
            for(int level=operator.equals("currentsmoothness")?3:2;level<=3;level++){
                both(level,"<< /MaxOpStack 8 >> setuserparams { 1 2 3 4 5 6 7 8 "+operator+
                        " } stopped { length 8 eq $error /errorname get /stackoverflow eq and } { false } ifelse",true);
            }
        }
    }

    @Test void colorAndScreenComponentsUseReals(){
        for(int level=1;level<=3;level++){
            for(String q:List.of("currentgray","currentrgbcolor","currenthsbcolor","currentscreen pop")){
                both(level,"[ "+q+" ] true exch { type /realtype eq and } forall",true);
            }
            if(level>1)both(level,"[currentcmykcolor currentcolor] true exch { type /realtype eq and } forall",true);
        }
    }
}
