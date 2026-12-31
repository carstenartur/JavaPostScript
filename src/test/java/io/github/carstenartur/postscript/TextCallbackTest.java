package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TextCallbackTest {
    private static void both(int first,String ps,Object... expected){
        for(int level=first;level<=3;level++){
            var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(expected),vm.executeObjects(ps),ps);
            assertEquals(List.of(expected),vm.executeStreaming(ps),ps);
        }
    }

    @Test void restoringFontsDoesNotUndoMotionOrOtherEffects(){
        both(1,"""
                /initial currentfont def 0 0 moveto
                { pop pop /Courier findfont setfont 2 3 rmoveto 7 setlinewidth } (ABC) kshow
                currentfont initial eq currentpoint currentlinewidth
                """,true,4d,6d,7d);
        both(2,"""
                /initial currentfont def
                { pop pop pop /Courier findfont setfont exit } (AB) cshow
                currentfont initial eq
                """,true);
    }

    @Test void nestedCallbacksRestoreTheSelectedLeafAndRoot(){
        both(2,CompositeAndType42Test.stateful(2)+"""
                /parent currentfont def
                { pop pop /leaf currentfont def rootfont parent eq
                  { pop pop pop /Courier findfont setfont } (x) cshow
                  currentfont leaf eq currentfont setfont
                } <01410042> cshow currentfont parent eq
                """,65d,true,true,66d,true,true,true);
    }

    @Test void failedCallbacksRestoreTheOriginalFont(){
        for(String op:List.of("kshow","cshow")){
            both(op.equals("kshow")?1:2,"""
                    /initial currentfont def 0 0 moveto
                    { { /Courier findfont setfont stop } (AB)
                    """+op+" } stopped { clear } if currentfont initial eq",true);
        }
    }

    private static final String BITMAP="""
            /B << /CIDFontType 4 /FontMatrix [1 0 0 1 0 0] /FontBBox [0 0 2 2] >>
               /CIDFont defineresource /f exch def
            /BitmapFontInit /ProcSet findresource begin
            [9 0 0 0 1 1] <80> 258 f addglyph end
            /C /Identity-H [/B] composefont setfont 0 0 moveto
            """;

    @Test void cidCallbackShowsTheMappedGlyphUsingTheLastByte(){
        both(3,BITMAP+"{ <02> show } <0102> cshow currentpoint",2d,9d,0d,9d,0d);
        both(3,BITMAP+"{ pop pop pop 3 0 2 <02> widthshow } <0102> cshow currentpoint",12d,0d);
    }

    @Test void cidCallbackGuardsDoNotLeak(){
        for(String text:List.of("()","<01>","<0102>")){
            both(3,BITMAP+"{ { "+text+" show } <0102> cshow } stopped "+
                    "{ clear $error /errorname get /rangecheck eq } if <0102> show currentpoint",true,9d,0d);
        }
    }
}
