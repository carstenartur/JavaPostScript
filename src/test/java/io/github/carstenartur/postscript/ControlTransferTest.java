package io.github.carstenartur.postscript;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Job boundaries cannot be checked by appending another PostScript predicate. */
class ControlTransferTest {
    @Test void uncaughtTransfersEndOnlyTheirOwnJob(){
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(10000).withLanguageLevel(LanguageLevel.of(level));
            for(String ps:List.of("1 exit 2","1 stop 2","{ 1 quit 2 } stopped 3","1 (exit) cvx exec 2")){
                assertEquals(List.of(1d),vm.executeObjects(ps),ps);
                assertEquals(List.of(1d),vm.executeStreaming(ps),ps);
            }
            assertEquals(List.of(3d),vm.executeObjects("1 2 add"));
            assertEquals(List.of(3d),vm.executeStreaming("1 2 add"));
        }
    }

    @Test void diagnosticsGoOnlyToAnEnabledVirtualOutput(){
        for(String operator:List.of("exit","stop")){
            var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),128);
            var vm=new Interpreter(10000,(name,text)->new GraphicsModel.Point(0,0),
                    10000,1000,1000,null,null,files).withLanguageLevel(LanguageLevel.LEVEL_3);
            assertEquals(List.of(1d),vm.executeStreaming("1 "+operator+" 2"));
            assertTrue(new String(files.output("%stdout"),StandardCharsets.US_ASCII).contains(operator));
        }
    }

    @Test void executableFileDoesNotIntroduceARunBoundary(){
        for(int level=2;level<=3;level++){
            var vm=new Interpreter(10000).withLanguageLevel(LanguageLevel.of(level));
            String file="(1 exit) 0 () /SubFileDecode filter cvx exec 2";
            assertEquals(List.of(1d),vm.executeObjects(file));
            assertEquals(List.of(1d),vm.executeStreaming(file));
            assertEquals(List.of(1d,3d),vm.executeStreaming("2 { "+file+" } repeat 3"));
        }
    }

    @Test void aCustomHandlerSeesTheScannerErrorAfterTheLastCompletedCommand(){
        String ps="""
                errordict /syntaxerror { type /stringtype eq stop } put
                (4 5 add {) cvx executeonly stopped 10
                """;
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(10000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(9d,true,true,10d),vm.executeObjects(ps));
            assertEquals(List.of(9d,true,true,10d),vm.executeStreaming(ps));
        }
    }

    @Test void repeatedExecOperatorsCannotBypassTheHostNestingLimit(){
        String ps="{ 150 { /exec load } repeat exec } stopped";
        var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.LEVEL_3);
        var failure=assertThrows(IllegalArgumentException.class,()->vm.executeStreaming(ps));
        assertTrue(failure.getMessage().contains("execution nesting limit"),failure::getMessage);
    }
}
