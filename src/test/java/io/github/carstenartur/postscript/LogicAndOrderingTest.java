package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Independent result checks, without calling the logical operators to check themselves. */
class LogicAndOrderingTest {
    private static void both(String program,List<?> expected){
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(150_000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(expected,vm.executeObjects(program),program);
            assertEquals(expected,vm.executeStreaming(program),program);
        }
    }

    @Test void truthTablesAndSignedPatterns(){
        for(boolean a:new boolean[]{false,true}){
            both(a+" not",List.of(!a));
            for(boolean b:new boolean[]{false,true}){
                String pair=a+" "+b+" ";
                both(pair+"and "+pair+"or "+pair+"xor",List.of(a&&b,a||b,a!=b));
            }
        }
        both("-2147483648 not 2147483647 not -2147483648 -1 and -2147483648 12 or -1 2147483647 xor",
                List.of(2147483647d,-2147483648d,-2147483648d,-2147483636d,-2147483648d));
    }
    @Test void zeroFillAtAndBeyondWordSize(){
        var job=new StringBuilder();
        var expected=new ArrayList<Double>();
        for(int shift:new int[]{Integer.MIN_VALUE,-64,-33,-32,-31,-16,-1,0,1,16,30,31,32,33,64,Integer.MAX_VALUE}){
            for(int n:new int[]{Integer.MIN_VALUE,-1,0,1,0x55AA55AA,Integer.MAX_VALUE}){
                job.append(n).append(' ').append(shift).append(" bitshift ");
                long word=Integer.toUnsignedLong(n);
                if(shift>=32||shift<=-32)word=0;
                else if(shift<0)word/=1L<<-shift;
                else word*=1L<<shift;
                expected.add((double)(int)word);
            }
        }
        both(job.toString(),expected);
    }
    @Test void everyFirstDifferenceUsesAnUnsignedByte(){
        var job=new StringBuilder();
        var expected=new ArrayList<Boolean>();
        for(int i=1;i<=255;i++){
            job.append("<00%02xFF> <00%02x00> lt ".formatted(i-1,i));
            expected.add(true);
        }
        both(job.toString(),expected);
    }
    @Test void longCommonPrefixesRespectTheJobLimit(){
        var vm=new Interpreter(500);
        var exception=assertThrows(IllegalArgumentException.class,
                ()->vm.executeStreaming("400 string dup 10 { 2 copy le pop } repeat"));
        assertTrue(exception.getMessage().contains("execution limit"),exception::getMessage);
    }
    @Test void preserveOperandsAndDistinguishMissingOperands(){
        for(String operator:List.of("and","or","xor","bitshift","lt","le","ge","gt")){
            both("{ true "+operator+" } stopped $error /errorname get",
                    List.of(true,true,new Interpreter.Name("stackunderflow")));
            both("{ 2 true "+operator+" } stopped $error /errorname get",
                    List.of(2d,true,true,new Interpreter.Name("typecheck")));
        }
        for(String operator:List.of("lt","le","ge","gt"))
            both("{ [] noaccess (x) "+operator+" } stopped { clear $error /errorname get } if",
                    List.of(new Interpreter.Name("typecheck")));
    }
}
