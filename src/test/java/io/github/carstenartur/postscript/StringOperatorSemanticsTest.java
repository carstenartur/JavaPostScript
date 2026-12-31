package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM 3rd ed. §§3.3, 3.7 and 8.2. Synthetic interval and stack checks. */
class StringOperatorSemanticsTest {
    private static void both(int level,String source,List<?> expected){
        var vm=new Interpreter(150_000).withLanguageLevel(LanguageLevel.of(level));
        assertEquals(expected,vm.executeObjects(source),source);
        assertEquals(expected,vm.executeStreaming(source),source);
    }
    @Test void firstOccurrenceInNonzeroIntervalsIncludesAllByteValues(){
        StringBuilder program=new StringBuilder();
        var expected=new ArrayList<Object>();
        for(int i=0;i<256;i++){
            int next=(i+1)&255;
            String value="%02x".formatted(i),suffix="%02x".formatted(next);
            program.append("<77").append(value).append(value).append(suffix).append("fe> 1 3 getinterval ")
                    .append("<33").append(value).append(suffix).append("55> 1 2 getinterval search ");
            String prefix=Character.toString(i);
            expected.addAll(List.of("",prefix+Character.toString(next),prefix,true));
        }
        for(int level=1;level<=3;level++)both(level,program.toString(),expected);
    }
    @Test void jobStackOverflowPreservesBothSearchOperands(){
        for(int level=2;level<=3;level++){
            for(String op:List.of("search","anchorsearch")){
                both(level,"<< /MaxOpStack 8 >> setuserparams { 1 2 3 4 5 6 (two) (t) "+op+
                        " } stopped { dup length 8 eq exch dup 6 get (two) eq exch 7 get (t) eq and and "+
                        "$error /command get /"+op+" load eq and $error /errorname get /stackoverflow eq and "+
                        "} { clear false } ifelse",List.of(true));
                both(level,"<< /MaxOpStack 8 >> setuserparams 1 2 3 4 5 6 (two) (z) "+op,
                        List.of(1d,2d,3d,4d,5d,6d,"two",false));
            }
        }
    }
    @Test void preserveInputsOnLanguageErrors(){
        for(int level=1;level<=3;level++){
            for(String op:List.of("search","anchorsearch")){
                both(level,"{ (abc) noaccess (b) "+op+" } stopped $error /errorname get",
                        List.of("abc","b",true,new Interpreter.Name("invalidaccess")));
                both(level,"{ false "+op+" } stopped $error /errorname get",
                        List.of(false,true,new Interpreter.Name("stackunderflow")));
            }
            both(level,"{ -1 string } stopped $error /errorname get",
                    List.of(-1d,true,new Interpreter.Name("rangecheck")));
        }
    }
    @Test void onlyExaminedBytesConsumeTheExecutionBudget(){
        var vm=new Interpreter(500);
        assertEquals(List.of(false),vm.executeStreaming("400 string (z) anchorsearch exch pop"));
        for(String source:List.of("400 string (z) search","400 string dup search","400 string cvn")){
            var failure=assertThrows(IllegalArgumentException.class,()->vm.executeStreaming(source));
            assertTrue(failure.getMessage().contains("execution limit"),failure::getMessage);
        }
    }
}
