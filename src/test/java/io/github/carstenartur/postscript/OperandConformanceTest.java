package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM 3rd ed. §§3.4, 8.2. All data and expected stack effects are synthetic. */
class OperandConformanceTest {
    private static void both(int level,String source,Object... expected){
        var vm=new Interpreter(20_000).withLanguageLevel(LanguageLevel.of(level));
        assertEquals(List.of(expected),vm.executeObjects(source),source);
        assertEquals(List.of(expected),vm.executeStreaming(source),source);
    }
    @Test void operatorErrorsKeepTheOriginalInputs(){
        for(int level=1;level<=3;level++){
            fails(level,"index","typecheck","7 0.0");
            fails(level,"index","rangecheck","7 -2147483648");
            fails(level,"index","stackunderflow","7 2147483647");
            fails(level,"roll","stackunderflow","7 2147483647 1");
            fails(level,"roll","typecheck","7 1 1.0");
            fails(level,"roll","typecheck","7 1 -0.5");
            fails(level,"roll","rangecheck","7 -1 0");
            fails(level,"roll","stackunderflow","7 7 0");
            fails(level,"cleartomark","unmatchedmark","7");
            fails(level,"counttomark","unmatchedmark","7");
            fails(level,"exch","stackunderflow","7");
        }
    }
    private static void fails(int level,String op,String error,String inputs){
        String source="{ "+inputs+" "+op+" } stopped "+
                "$error /command get /"+op+" load eq $error /errorname get /"+error+" eq "+
                "$error /ostack get aload pop";
        var operands=new Interpreter(20_000).withLanguageLevel(LanguageLevel.of(level)).executeObjects(inputs);
        var expected=new java.util.ArrayList<>(operands);
        expected.addAll(List.of(true,true,true));
        expected.addAll(operands);
        both(level,source,expected.toArray());
    }
    @Test void fullStackCanRearrangeItemsAndFreeSpace(){
        for(int level=2;level<=3;level++){
            both(level,"<< /MaxOpStack 8 >> setuserparams 1 2 3 4 5 6 7 6 index exch pop count",
                    1d,2d,3d,4d,5d,6d,1d,7d);
        }
    }
    @Test void limitedStackReportsPushErrorsBeforeDiscardingItsContents(){
        for(int level=2;level<=3;level++){
            for(String item:List.of("true","false","null","mark","[","dup","count","counttomark")){
                String command=item.equals("[")?"([) cvn load":"/"+item+" load";
                both(level,"<< /MaxOpStack 8 >> setuserparams { mark 1 2 3 4 5 6 7 "+item+
                        " } stopped { dup length 8 eq exch dup 0 get mark eq exch 7 get 7 eq and and "+
                        "$error /command get "+command+" eq and $error /errorname get /stackoverflow eq and "+
                        "} { clear false } ifelse",true);
            }
        }
    }
    @Test void extremeRotationsFollowThePermutationAcrossStackStorageGrowth(){
        for(int level=1;level<=3;level++){
            for(int j:new int[]{Integer.MIN_VALUE,-197,-1,0,1,197,Integer.MAX_VALUE}){
                String ps="0 1 96 {} for 97 "+j+" roll";
                var expected=new Object[97];
                for(int n=0;n<97;n++)expected[n]=(double)Math.floorMod(n-(long)j,97);
                both(level,ps,expected);
            }
        }
    }
}
