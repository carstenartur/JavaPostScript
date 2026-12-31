package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM 3rd ed. §§3.2, 3.14 and 8.2, exercised with the local 32-bit integer domain. */
class NumericConversionSemanticsTest {
    private static void both(String program,List<?> expected){
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(150_000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(expected,vm.executeObjects(program),program);
            assertEquals(expected,vm.executeStreaming(program),program);
        }
    }

    @Test void allRadicesUseTheIntegerBitPatternExceptDecimal(){
        var program=new StringBuilder();
        var expected=new ArrayList<String>();
        for(int base=2;base<=36;base++){
            for(int n:new int[]{Integer.MIN_VALUE,-23,0,9,Integer.MAX_VALUE}){
                String text=base==10?Integer.toString(n):Long.toString(n&0xffffffffL,base).toUpperCase(Locale.ROOT);
                program.append(n).append(' ').append(base).append(' ').append(text.length()).append(" string cvrs ");
                expected.add(text);
            }
        }
        both(program.toString(),expected);
    }

    @Test void truncateBeforeCheckingTheMachineBoundary(){
        both("2147483647.5 cvi -2147483648.5 cvi 2147483647.5 16 8 string cvrs -2147483648.5 16 8 string cvrs",
                List.of(2147483647d,-2147483648d,"7FFFFFFF","80000000"));
        for(String value:List.of("2147483648","-2147483649")){
            both("{ "+value+" cvi } stopped $error /errorname get /rangecheck eq",
                    List.of(Double.valueOf(value),true,true));
            both("{ "+value+" 2 (ab) cvrs } stopped $error /errorname get /rangecheck eq",
                    List.of(Double.valueOf(value),2d,"ab",true,true));
        }
    }

    @Test void failedConversionsPreserveInputsAndDestinationBytes(){
        both("{ (more) (xyz) cvs } stopped $error /errorname get /rangecheck eq",
                List.of("more","xyz",true,true));
        both("{ (more) executeonly (abcde) cvs } stopped $error /errorname get /invalidaccess eq",
                List.of("more","abcde",true,true));
        both("{ 8192 16 (xyz) cvrs } stopped $error /errorname get /rangecheck eq",
                List.of(8192d,16d,"xyz",true,true));
        both("{ false () cvrs } stopped $error /errorname get /stackunderflow eq",
                List.of(false,"",true,true));
        for(String op:List.of("cvi","cvr")){
            both("{ (  % note) "+op+" } stopped $error /errorname get /syntaxerror eq",
                    List.of("  % note",true,true));
        }
    }

    @Test void onlyExaminedInputBytesCountAgainstTheExecutionBudget(){
        var vm=new Interpreter(500);
        for(String op:List.of("cvi","cvr")){
            assertEquals(List.of(7d),vm.executeStreaming("400 string dup 0 55 put "+op));
            var failure=assertThrows(IllegalArgumentException.class,()->vm.executeStreaming("400 string "+op));
            assertTrue(failure.getMessage().contains("execution limit"),failure::getMessage);
        }
    }
}
