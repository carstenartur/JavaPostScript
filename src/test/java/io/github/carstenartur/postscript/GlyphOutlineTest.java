package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GlyphOutlineTest {
    private static void both(int first,String ps,Object... expected){
        for(int level=first;level<=3;level++){
            var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(expected),vm.executeObjects(ps),ps);
            assertEquals(List.of(expected),vm.executeStreaming(ps),ps);
        }
    }

    @Test void strokeExpansionDependsOnFlag(){
        String program="""
                /Line << /FontType 3 /FontMatrix matrix /FontBBox [0 -1 4 1] /Encoding 256 array
                /BuildChar { pop pop 8 0 setcharwidth 2 setlinewidth 0 0 moveto 4 0 lineto stroke }
                >> definefont setfont 0 0 moveto (A)
                """;
        both(2,program+"true charpath pathbbox",0d,-1d,4d,1d);
        both(2,program+"false charpath pathbbox",0d,0d,4d,0d);
    }

    @Test void cidGlyphNumberIsNotTruncatedToAByte(){
        both(3,"""
                /B << /CIDFontType 4 /FontBBox [0 0 1 1] /FontMatrix matrix >> definefont /f exch def
                /BitmapFontInit /ProcSet findresource begin [9 0 0 0 1 1] <80> 258 f addglyph end
                f setfont 1 2 moveto 258 glyphshow currentpoint
                """,10d,2d);
    }
}
