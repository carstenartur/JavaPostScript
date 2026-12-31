package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BFMappingTest {
    private final Interpreter interpreter=new Interpreter(100000,new PortableTrueType());
    private static final String FONT="""
            /enc 256 array def enc 65 /A put enc 66 /B put enc 67 /C put
            /BF << /FontType 3 /FontName /BF /FontMatrix [1 0 0 1 0 0] /FontBBox [0 0 1 1]
                /Encoding enc /BuildGlyph {
                    exch pop << /A 2 /B 3 /C 4 /Special 5 /.notdef 1 >> exch get 0 setcharwidth
                    0 0 1 1 rectfill
                } >> definefont pop
            """;
    private static final String BEGIN="/CIDInit /ProcSet findresource begin 12 dict begin begincmap ";
    private static final String SPACE="1 begincodespacerange <00> <ff> endcodespacerange ";
    private static final String END=" endcmap /Local currentdict /CMap defineresource pop end end ";
    private static final String SET="/Comp /Local [/BF] composefont 2 scalefont setfont ";

    @Test void encodedAndUnencodedGlyphsWorkInShowAndStringwidth(){
        String prefix=FONT+BEGIN+SPACE+"2 beginbfchar <01> <41> <02> /Special endbfchar"+END+SET;
        String display="1 1 moveto <0102> show ";
        var expected=List.of(14d,0d,15d,1d);
        String program=prefix+"<0102> stringwidth "+display+"currentpoint";
        assertEquals(expected,interpreter.execute(program));
        assertEquals(expected,interpreter.executeStreaming(program));
        assertEquals(2,interpreter.render(prefix+"<0102> stringwidth pop pop "+display).drawings().size());
        assertEquals(List.of(2d,0d),interpreter.execute(prefix+"<03> stringwidth"));
    }

    @Test void inheritedRangesKeepTheirOffsetsAndCopiedNames(){
        String base=FONT+BEGIN+"1 begincodespacerange <1000> <10ff> endcodespacerange "+
                "/names [/Special /B] def 2 beginbfrange <1000> <1002> <41> <1003> <1004> names endbfrange "+
                "names 0 /A put"+END;
        String override=BEGIN+"/Local usecmap 1 beginbfchar <1001> /Special endbfchar"+
                END.replace("/Local","/Derived")+SET.replace("/Local","/Derived");
        assertEquals(List.of(4d,10d,8d,10d,6d),interpreter.execute(base+override+
                "<1000> stringwidth pop <1001> stringwidth pop <1002> stringwidth pop "+
                "<1003> stringwidth pop <1004> stringwidth pop"));
    }

    @Test void usefontSelectsByIndexAndFontKeysResolveBeforeComposition(){
        String prefix=FONT+BEGIN+SPACE+"1 beginbfchar <10> /A endbfchar "+
                "1 usefont 1 beginbfrange <11> <12> <41> endbfrange"+END+
                "/Comp /Local [(BF) /BF findfont 3 scalefont] composefont "+
                "dup /Encoding get aload pop 3 -1 roll setfont ";
        assertEquals(List.of(0d,1d,17d,0d),interpreter.execute(prefix+"<101112> stringwidth"));
    }

    @Test void baseAndCidDescendantsCanShareOneCmap(){
        String mixed=FONT+ExtendedOperatorsTest.cidFont()+BEGIN+SPACE+
                "1 begincidchar <01> 1 endcidchar 1 usefont 1 beginbfchar <02> /Special endbfchar"+
                END+"/Mixed /Local [/CID /BF] composefont 10 scalefont setfont ";
        assertEquals(56,interpreter.execute(mixed+"<0102> stringwidth").getFirst(),.001);
        assertEquals(2,interpreter.render(mixed+"0 0 moveto <0102> show").drawings().size());
    }

    @Test void namedType42GlyphsAlsoSupplyOutlines(){
        String prefix=CompositeAndType42Test.type42()+BEGIN+SPACE+
                "1 beginbfchar <01> /triangle endbfchar"+END+
                "/Comp /Local [/Triangle] composefont 10 scalefont setfont ";
        assertEquals(6,interpreter.execute(prefix+"<01> stringwidth").getFirst(),.001);
        assertEquals(6,interpreter.execute(prefix+"0 0 moveto <01> true charpath currentpoint").getFirst(),.001);
        assertFalse(interpreter.render(prefix+"0 0 moveto <01> true charpath fill").drawings().getFirst().path().isEmpty());
    }

    @Test void invalidTuplesAndSelectorsAreRejected(){
        for(String row:List.of("1 beginbfchar <01> 1 endbfchar","1 beginbfchar <01> <41> endbfrange",
                "1 beginbfchar <01> <> endbfchar","1 beginbfrange <01> <02> <ff> endbfrange",
                "1 beginbfrange <01> <02> [/A] endbfrange","1 beginbfrange <01> <02> [/A 5] endbfrange",
                "1 beginbfrange <01> <02> [/A /B] noaccess endbfrange",
                "1 begincidchar <01> 1 endcidchar","1 usefont 1 beginbfchar <01> /A endbfchar")){
            assertThrows(IllegalArgumentException.class,()->interpreter.execute(FONT+BEGIN+SPACE+row+END+SET),row);
        }
        assertEquals(List.of(false,false,false,false),interpreter.executeObjects(
                "systemdict /beginbfchar known systemdict /endbfchar known "+
                "systemdict /beginbfrange known systemdict /endbfrange known"));
    }
}
