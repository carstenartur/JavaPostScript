package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CompositeTraversalTest {
    private static String chain(int pairs){
        String fixture="""
                /Base << /FontType 3 /FontMatrix matrix /FontBBox [0 0 1 1]
                  /Encoding StandardEncoding /BuildChar { pop pop 3 0 setcharwidth }
                >> definefont /child exch def
                /CIDInit /ProcSet findresource begin 15 dict begin begincmap
                  1 begincodespacerange <00> <ff> endcodespacerange
                  1 beginbfchar <41> <0041> endbfchar
                endcmap /Local currentdict /CMap defineresource pop end end
                """;
        return fixture+"""
                /Layer << /FontType 0 /FontMatrix matrix /FMapType 2
                  /Encoding [0] /FDepVector [child] >> definefont /fixed exch def
                /Mixed /Local [fixed] composefont /child exch def
                """.repeat(pairs)+"child setfont (A) stringwidth";
    }

    @Test void alternatingMappingKindsShareOneDepthLimit(){
        var vm=new Interpreter(200_000).withLanguageLevel(LanguageLevel.LEVEL_3);
        assertEquals(List.of(3d,0d),vm.executeStreaming(chain(8)));
        assertEquals(List.of(3d,0d),vm.executeObjects(chain(8)));
        var error=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(chain(9)));
        assertTrue(error.getMessage().contains("limitcheck"));
    }
}
