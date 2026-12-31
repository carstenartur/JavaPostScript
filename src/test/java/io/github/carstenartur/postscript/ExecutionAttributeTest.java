package io.github.carstenartur.postscript;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** PLRM §§3.3.2, 3.5.5 and 3.14.2. A reference can change while its data is shared. */
class ExecutionAttributeTest {
    private static void both(Interpreter vm,String program,Object... expected){
        assertEquals(List.of(expected),vm.executeObjects(program),program);
        assertEquals(List.of(expected),vm.executeStreaming(program),program);
    }

    @Test void publicValuesAndExecutableTypeDispatch(){
        for(LanguageLevel level:LanguageLevel.values()){
            var vm=new Interpreter(100000).withLanguageLevel(level);
            both(vm,"/integertype { 19 } def 1 type dup exec 7 cvx true cvx",
                    new Interpreter.Name("integertype"),19d,7d,true);
            both(vm,"/x /add load cvlit def 3 6 x exec cvx exec",9d);
            both(vm,"save 0 dict cvx begin { restore } stopped $error /errorname get end exch pop exch restore",
                    new Interpreter.Name("invalidrestore"));
        }
    }

    @Test void equalityAndTransferIgnoreTheFlagButEnumerationPreservesIt(){
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.of(level));
            for(String key:List.of("1","true","/add load","0 dict","mark")){
                both(vm,"/k "+key+" def /d 1 dict def d /k load cvx 3 put d /k load get "+
                        "d { pop xcheck } forall",3d,true);
            }
            if(level>=2)both(vm,"/d 1 dict def d 9 cvx 1 put save d 9 undef restore d {pop xcheck} forall",true);
            both(vm,"1 dict 1 dict cvx copy xcheck /q 1 dict cvx def q begin currentdict q eq end",true,true);
            both(vm,"{ 1 cvx false add } stopped pop pop xcheck",true);
        }
    }

    @Test void scalarFlagsAndRealTypeSurviveBinarySequences(){
        for(int mode=1;mode<=4;mode++){
            var out=new VirtualFileSystem(Map.of(),Set.of("%stdout"),10000);
            var job=new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,null,out)
                    .withLanguageLevel(LanguageLevel.LEVEL_3);
            String setup=mode+" setobjectformat ";
            job.executeObjects(setup+"[7 cvx false cvx null cvx 9.0 cvx] 0 printobject 23 cvx 0 printobject");
            String data=new String(out.output("%stdout"),StandardCharsets.ISO_8859_1);
            both(job,setup+data+" xcheck exch aload pop dup type /realtype eq exch xcheck "+
                    "3 -1 roll xcheck 4 -1 roll xcheck 5 -1 roll xcheck",true,true,true,true,true,true);
        }
    }
}
