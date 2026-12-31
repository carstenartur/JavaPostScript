package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Cross-font tests use synthetic, unencrypted, project-authored glyphs. */
class FontIntegrationTest {
    private static Interpreter interpreter(int level){
        return new Interpreter(200_000,new PortableTrueType()).withLanguageLevel(LanguageLevel.of(level));
    }

    @Test void hostFamiliesSupportLatinOutlines(){
        var host=new io.github.carstenartur.postscript.render.Java2DFontMetrics();
        for(String name:FontManager.STANDARD_FONTS){
            if(name.equals("Symbol")||name.equals("ZapfDingbats"))continue;
            assertTrue(host.advance(name,"A").x()>0,name);
            assertFalse(host.outline(name,"A").isEmpty(),name);
        }
    }

    @Test void portableType42SelectorsAndFallback(){
        var vm=interpreter(3);
        String font=CompositeAndType42Test.type42();
        assertEquals(List.of(6d,0d),vm.executeStreaming(font+"(A) stringwidth"));
        assertEquals(List.of(true),vm.executeObjects(font+"(B) stringwidth pop 0 0 moveto /.notdef glyphshow currentpoint pop eq"));
        String broken=font.replace("/triangle 1","/triangle 9999");
        var error=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(broken+"(A) stringwidth"));
        assertTrue(error.getMessage().contains("invalidfont"));
    }

    @Test void recursiveGlyphTerminatesAtTheBuilderLimit(){
        String program="""
                /F 8 dict dup begin /FontType 3 def /FontMatrix matrix def
                /FontBBox [0 0 2 2] def /Encoding StandardEncoding def
                /BuildChar {pop pop 3 0 setcharwidth 0 0 moveto (A) show} def end
                definefont setfont 1 1 moveto (A) show
                """;
        for(int level=1;level<=3;level++){
            var vm=interpreter(level);
            var failure=assertThrows(IllegalArgumentException.class,()->vm.executeStreaming(program));
            assertTrue(failure.getMessage().contains("limitcheck"));
        }
    }

    @Test void transformsAndCachePressurePreserveWidths(){
        String program="""
                /F 8 dict dup begin /FontType 3 def /FontMatrix matrix def
                /FontBBox [0 0 2 2] def /Encoding StandardEncoding def
                /BuildChar {pop pop 3 0 0 0 2 2 setcachedevice
                  2 2 true [1 0 0 -1 0 2] { <c0c0> } imagemask} def end
                definefont /original exch def
                0 0 moveto
                1 1 202 { 256 div original exch scalefont setfont (AA) show } for
                currentpoint cachestatus pop pop exch pop 4 2 roll pop pop
                """;
        for(int level=1;level<=3;level++){
            var vm=interpreter(level);
            assertEquals(List.of(123018d/256,0d,200d,200d),vm.executeStreaming(program));
            assertEquals(List.of(123018d/256,0d,0d,0d),vm.executeObjects("0 setcachelimit "+program));
        }
    }

    @Test void typeOneSubroutineChangeRefreshesBothAdvanceAndContour(){
        String program="""
                /subs [<8b900d8b8b158f8b058b8f05090b>] def
                /F 8 dict dup begin /FontType 1 def /Encoding StandardEncoding def
                /FontMatrix matrix def /FontBBox [0 0 10 10] def
                /Private 2 dict dup begin /lenIV -1 def /Subrs subs def end def
                /CharStrings 2 dict dup begin /A <8b0a0e> def /.notdef <8b8d0d0e> def end def
                end definefont setfont
                /sample {newpath 0 0 moveto (A) true charpath currentpoint pop
                    pathbbox exch pop exch pop exch pop} def
                sample save subs 0 <8b920d8b8b15918b058b9105090b> put
                sample 3 -1 roll restore sample
                """;
        for(int level=2;level<=3;level++){
            var vm=interpreter(level);
            var expected=List.of(5d,4d,7d,6d,5d,4d);
            assertEquals(expected,vm.executeObjects(program));
            assertEquals(expected,vm.executeStreaming(program));
        }
    }
}
