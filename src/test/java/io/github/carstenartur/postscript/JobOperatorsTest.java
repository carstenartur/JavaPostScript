package io.github.carstenartur.postscript;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JobOperatorsTest {
    private static void console(String input,String program,List<?> expected,String output){
        for(int level=1;level<=3;level++)for(boolean streaming:List.of(false,true)){
            var fs=new VirtualFileSystem(Map.of("%stdin",input.getBytes(StandardCharsets.ISO_8859_1)),
                    Set.of("%stdout"),4096);
            var job=new Interpreter(40000,new PortableTrueType(),10000,1000,1000,null,null,fs)
                    .withLanguageLevel(LanguageLevel.of(level));
            assertEquals(expected,streaming?job.executeStreaming(program):job.executeObjects(program));
            assertEquals(output,new String(fs.output("%stdout"),StandardCharsets.ISO_8859_1));
        }
    }

    @Test void promptsFollowStatementsAcrossCommentsStringsAndProcedures(){
        String source="1 % {\r\n{2\n add} exec\r(a\nb) length add";
        console(source,"true echo start 8",List.of(6d,8d),"PS>1 % {\r\nPS>{2\n add} exec\rPS>(a\nb) length add");
    }

    @Test void promptAndEchoCanChangeBetweenStatements(){
        console("/prompt {(next) print} def false echo\n9\n","true echo executive",List.of(9d),
                "PS>/prompt {(next) print} def false echo\nnext");
    }

    @Test void currentfileClosesAtStatementBoundary(){
        console("/f currentfile def\nf status","executive 42",List.of(false,42d),"PS>PS>");
    }

    @Test void recursiveConsoleIsRejectedAndOuterInputResumes(){
        console("executive","{start} stopped {clear $error /errorname get /invalidaccess eq} if 7",
                List.of(true,7d),"PS>");
    }

    @Test void quitDiscardsFutureStatementsAndFlushesOutput(){
        console("7 (done) print quit\n8","{executive} stopped 9",List.of(7d),"PS>done");
    }

    @Test void earlierQuitLeavesMalformedFutureInputUnread(){
        console("1 quit\n(unfinished","executive 2",List.of(1d),"PS>");
    }
}
