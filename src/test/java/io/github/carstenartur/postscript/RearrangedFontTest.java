package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM 3rd ed. §§5.11.4, 8.2 and Adobe TN 5014 §§6–7. Original synthetic fonts. */
class RearrangedFontTest {
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType());
    private static final String FONTS="""
            /letters 256 array def letters 65 /One put letters 66 /Two put
            /Main << /FontType 3 /FontMatrix [1 0 0 1 0 0] /FontBBox [0 0 1 1] /Encoding letters
                /BuildGlyph {exch pop /One eq {1} {2} ifelse 0 setcharwidth 0 0 1 1 rectfill}
            >> definefont pop
            /Alt << /FontType 3 /FontMatrix [2 0 0 3 1 4] /FontBBox [0 0 1 1] /Encoding letters
                /BuildGlyph {exch pop /One eq {1} {2} ifelse 0 setcharwidth 0 0 1 1 rectfill}
            >> definefont pop
            """;
    private static final String INIT="/CIDInit /ProcSet findresource begin ";
    private static final String TURN="[0 1 -1 0 7 11]";
    private static final String OPEN="/Mix [/Main /Alt /Alt] beginrearrangedfont ";
    private static final String CLOSE=" endrearrangedfont end /Mix findfont setfont ";

    private void both(String source,Object... expected){
        assertEquals(List.of(expected),vm.executeObjects(source));
        assertEquals(List.of(expected),vm.executeStreaming(source));
    }

    @Test void makefontAndUseMatrixActInTheSameOrder(){
        String setup=FONTS+"/Alt findfont "+TURN+" makefont dup /FontMatrix get aload pop 7 -1 roll setfont (A) stringwidth ";
        both(setup,0d,2d,-3d,0d,3d,12d,0d,2d);
        String program=FONTS+INIT+OPEN+"1 beginusematrix "+TURN+" endusematrix "+
                "1 usefont 1 beginbfchar <43> /One endbfchar "+
                "2 usefont 1 beginbfrange <44> <45> <41> endbfrange"+CLOSE;
        // The unchanged letters, turned glyph and second copy of Alt have different metrics.
        both(program+"(ABCDE) stringwidth 1 2 moveto (ABCDE) show currentpoint ",9d,2d,10d,4d);
        var marks=vm.render(program+"1 2 moveto (C) show").drawings();
        assertEquals(1,marks.size());
        assertEquals(new GraphicsModel.Point(4,14),((GraphicsModel.Move)marks.getFirst().path().getFirst()).point());
    }

    @Test void ordinaryCMapTracksTransformsPerFontAndCopiesMatrixOperands(){
        String ps=FONTS+INIT+"""
            20 dict begin begincmap
            /m [3 0 0 4 0 0] def 0 beginusematrix m endusematrix m 0 9 put
            1 begincodespacerange <10> <12> endcodespacerange
            1 beginbfchar <10> /One endbfchar
            1 usefont 1 beginbfrange <11> <12> <41> endbfrange
            endcmap /BaseMap currentdict /CMap defineresource pop end
            20 dict begin begincmap /BaseMap usecmap 1 beginusematrix [5 0 0 1 0 0] endusematrix
            endcmap /DerivedMap currentdict /CMap defineresource pop end end
            /Original /BaseMap [/Main /Main] composefont setfont <101112> stringwidth
            /Derived /DerivedMap [/Main /Main] composefont setfont <101112> stringwidth
            /Main findfont setfont (AB) stringwidth
            """;
        both(ps,6d,0d,18d,0d,3d,0d);
    }

    @Test void cidTemplatePreservesUnchangedCodesAndBorrowsMultiByteDestinations(){
        String ps=ExtendedOperatorsTest.cidFont()+FONTS+"/Base /Identity-H [/CID] composefont pop "+INIT+"""
            /Mix [/Base /Main /Base] beginrearrangedfont
            1 usefont 1 beginbfchar <0002> /Two endbfchar
            2 usefont 2 beginusematrix [2 0 0 1 0 0] endusematrix
            1 beginbfchar <0003> <0001> endbfchar
            endrearrangedfont end /Mix findfont 10 scalefont setfont
            """;
        for(var values:List.of(vm.executeObjects(ps+"<000100020003> stringwidth"),vm.executeStreaming(ps+"<000100020003> stringwidth"))){
            assertEquals(38d,(Double)values.getFirst(),.001);
            assertEquals(0d,values.getLast());
        }
        assertEquals(3,vm.render(ps+"0 0 moveto <000100020003> show").drawings().size());
    }

    @Test void cidMatrixAppliesToWidthsAndOutlines(){
        String ps=ExtendedOperatorsTest.cidFont()+INIT+"""
            10 dict begin begincmap /Identity-H usecmap
            0 beginusematrix [0 2 -1 0 0 0] endusematrix
            endcmap /Spin currentdict /CMap defineresource pop end end
            /Turn /Spin [/CID] composefont 10 scalefont setfont
            """;
        var metrics=vm.execute(ps+"<0001> stringwidth 1 2 moveto <0001> true charpath currentpoint");
        for(int i=0;i<4;i++)assertEquals(List.of(0d,12d,1d,14d).get(i),metrics.get(i),.001);
    }

    @Test void restoreRollsBackRearrangementsAndPendingMatrices(){
        both(FONTS+INIT+OPEN+"""
            save 1 beginusematrix [7 0 0 4 0 0] endusematrix restore
            1 usefont 1 beginbfchar <41> /One endbfchar
            """+CLOSE+"(A) stringwidth",2d,0d);
        both(FONTS+INIT+"save "+OPEN+" endrearrangedfont restore end FontDirectory /Mix known ",false);
    }

    @Test void derivedFontsUseSourceVmAndGlobalFontsSurviveLocalRestore(){
        both(FONTS+"/Main findfont true setglobal 2 scalefont gcheck currentglobal",false,true);
        both("true setglobal "+FONTS+INIT+OPEN+"1 usefont 1 beginbfchar <43> /Two endbfchar "+
                "endrearrangedfont end false setglobal save /Mix findfont 4 scalefont exch restore "+
                "dup gcheck exch dup /FDepVector get gcheck exch setfont (AC) stringwidth currentglobal",
                true,true,20d,0d,false);
        both(FONTS+INIT+OPEN+"true setglobal {endrearrangedfont} stopped "+
                "{clear $error /errorname get /invalidaccess eq} if GlobalFontDirectory /Mix known",true,false);
    }

    @Test void nestedComponentsRejectInvalidDestinationCodesAndAreBounded(){
        String setup=FONTS+INIT+"""
             10 dict begin begincmap 1 begincodespacerange <8001> <8003> endcodespacerange
             1 beginbfrange <8001> <8002> <41> endbfrange
             endcmap /Narrow currentdict /CMap defineresource pop end
             /Parent /Narrow [/Main] composefont pop
             /New [/Main /Parent] beginrearrangedfont 1 usefont
             """;
        both(setup+"1 beginbfrange <01> <02> <8001> endbfrange endrearrangedfont end "+
                "/New findfont setfont <0102> stringwidth",3d,0d);
        both(setup+"1 beginbfrange <01> <02> <8003> endbfrange {endrearrangedfont} stopped "+
                "{$error /errorname get /rangecheck eq} if",true);
        String nested=FONTS+INIT+"/Keep /Main findfont definefont pop "+
                "18 { /Keep [/Keep /Main] beginrearrangedfont endrearrangedfont } repeat "+
                "end /Keep findfont setfont (A) stringwidth";
        var error=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(nested));
        assertTrue(error.getMessage().startsWith("limitcheck"),error::getMessage);
    }

    @Test void invalidPairsIndicesAndCodesFailBeforeDefinition(){
        for(String invalid:List.of("endrearrangedfont","0 beginusematrix",OPEN+"0 beginusematrix",OPEN+"3 usefont",
                OPEN+"1 beginbfchar",OPEN+"1 beginusematrix endrearrangedfont",
                OPEN+"1 beginusematrix [1 0 1] endusematrix",
                OPEN+"1 beginusematrix [1 0 0 1 0 0] noaccess endusematrix",
                OPEN+"1 usefont 1 beginbfchar <0001> /One endbfchar endrearrangedfont",
                OPEN+"1 usefont 1 beginbfchar <01> <0001> endbfchar endrearrangedfont",
                "/Mix [/Main /NoSuchFont] beginrearrangedfont endrearrangedfont")){
            both(FONTS+INIT+"{"+invalid+"} stopped {clear true} {false} ifelse FontDirectory /Mix known",true,false);
        }
        both("systemdict /beginrearrangedfont known systemdict /endusematrix known",false,false);
    }
}
