package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM §§3.3, 3.7.2 and 8.2, including errors observed through other references. */
class ArrayOperatorSemanticsTest {
    private static void both(int level,String source,List<?> expected){
        var vm=new Interpreter(250_000).withLanguageLevel(LanguageLevel.of(level));
        assertEquals(expected,vm.executeObjects(source),source);
        assertEquals(expected,vm.executeStreaming(source),source);
    }
    @Test void overlappingTransfersUseTheOriginalCells(){
        for(int level=1;level<=3;level++){
            for(int start=0;start<=5;start++)for(int dest=0;dest<=5;dest++){
                var program=new StringBuilder("/a [0 1 2 3 4 5 6 7 8] def ");
                var expected=new ArrayList<Double>();
                for(String op:List.of("copy","putinterval")){
                    String source="a "+start+" 4 getinterval";
                    program.append("save ");
                    // Reference the same cells as executable and literal arrays.
                    if(op.equals("copy"))program.append(source+" cvx a "+dest+" 4 getinterval copy pop ");
                    else program.append("a cvx "+dest+" "+source+" putinterval ");
                    program.append("a aload pop 10 -1 roll restore ");
                    for(int i=0;i<9;i++)expected.add((double)(i>=dest&&i<dest+4?i-dest+start:i));
                }
                both(level,program.toString(),expected);
            }
        }
    }
    @Test void globalStoresCheckEveryInputBeforeChangingAnAlias(){
        for(int level=2;level<=3;level++){
            for(String target:List.of("a","a cvx","a 0 3 getinterval")){
                for(String values:List.of("(local) 5 6","4 (local) 6","4 5 (local)")){
                    for(String op:List.of(values+" "+target+" astore",target+" 0 ["+values+"] putinterval",
                            "["+values+"] "+target+" copy")){
                        both(level,"true setglobal /a [1 2 3] def false setglobal { "+op+
                                " } stopped { clear $error /errorname get a aload pop } if",
                                List.of(new Interpreter.Name("invalidaccess"),1d,2d,3d));
                    }
                }
            }
        }
    }
    @Test void successfulGlobalTransfersSurviveRestore(){
        for(int level=2;level<=3;level++){
            both(level,"true setglobal /a 3 array def false setglobal save "+
                    "1 2 3 a astore pop a 1 [7] putinterval [9] a copy pop restore a aload pop",
                    List.of(9d,7d,3d));
        }
    }
    @Test void stackLimitReportsOriginalOperands(){
        for(int level=2;level<=3;level++){
            for(String op:List.of("aload","copy","currentpacking")){
                String input=switch(op){
                    case "aload" -> "1 2 3 4 5 6 2 array";
                    case "copy" -> "1 2 3 4 5 6 3";
                    default -> "1 2 3 4 5 6 7 8";
                };
                both(level,"<< /MaxOpStack 8 >> setuserparams { "+input+" "+op+
                        " } stopped { length $error /errorname get $error /command get /"+op+" load eq } if",
                        List.of(op.equals("currentpacking")?8d:7d,new Interpreter.Name("stackoverflow"),true));
            }
        }
    }
    @Test void ordinaryArraysCanReachTheTypicalLimit(){
        for(int level=1;level<=3;level++){
            both(level,"65535 array dup 65534 get null eq exch dup 65534 7 put 65534 get",List.of(true,7d));
        }
    }
}
