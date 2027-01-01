package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CMapBlockTest {
    private static final String OPEN="/CIDInit /ProcSet findresource begin 20 dict begin begincmap ";

    @Test void perBlockLimitAndRecovery(){
        var vm=new Interpreter(200000).withLanguageLevel(LanguageLevel.LEVEL_3);
        for(String kind:List.of("codespacerange","cidchar","cidrange","bfchar","bfrange","notdefchar","notdefrange")){
            String tuple=switch(kind){
                case "codespacerange" -> "dup ";
                case "bfchar" -> "/A ";
                case "bfrange" -> "dup <41> ";
                case "cidchar","notdefchar" -> "7 ";
                default -> "dup 7 ";
            };
            String block="100 begin"+kind+" 0 1 99 {1 string dup 0 4 -1 roll put "+tuple+"} for end"+kind+" ";
            String ps=OPEN+"{101 begin"+kind+"} stopped {clear $error /errorname get /rangecheck eq} {false} ifelse "+
                    block+"1 begin"+kind+" <ff> "+tuple+"end"+kind+" endcmap end end";
            assertEquals(List.of(true),vm.executeObjects(ps),kind);
            assertEquals(List.of(true),vm.executeStreaming(ps),kind);
        }
    }

    @Test void compatibilityStillAcceptsLargerBlocks(){
        String ps=OPEN+"101 begincidchar 0 1 100 {1 string dup 0 4 -1 roll put 7} for endcidchar endcmap end end true";
        assertEquals(List.of(true),new Interpreter(200000).executeObjects(ps));
    }
}
