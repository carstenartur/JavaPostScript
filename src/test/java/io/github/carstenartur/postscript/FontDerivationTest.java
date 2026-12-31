package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FontDerivationTest {
    private static void both(String source,Object... expected){
        for(int level=2;level<=3;level++){
            var vm=new Interpreter(200000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(expected),vm.executeObjects(source));
            assertEquals(List.of(expected),vm.executeStreaming(source));
        }
    }

    @Test void nestedCompositesExposePropagatedMatricesAndApplyThemOnce(){
        both(CompositeAndType42Test.stateful(2)+"""
                /child currentfont def
                /Top << /FontType 0 /FontMatrix [2 0 0 2 0 0] /FMapType 2
                   /Encoding [0] /FDepVector [child] >> definefont
                3 scalefont 2 scalefont setfont
                currentfont /FDepVector get 0 get dup child ne exch
                dup /FontMatrix get 0 get exch /FDepVector get 0 get child /FDepVector get 0 get eq
                <000041> stringwidth pop 100 mul round
                """,true,120d,true,7200d);
    }

    @Test void chainedTransformTracksOriginAndTranslation(){
        both("""
                /original /Courier findfont def
                original [2 0 0 3 4 5] makefont [0 1 -1 0 7 11] makefont
                dup /OrigFont get original eq exch /ScaleMatrix get aload pop
                """,true,0d,2d,-3d,0d,2d,15d);
    }

    @Test void failedLookupLeavesThePreviousSelectionIntact(){
        both("""
                /Courier 12 selectfont /before currentfont def
                /findfont { pop 1 dict } def
                { /MissingFamily 15 selectfont } stopped { clear $error /errorname get /invalidfont eq } if
                currentfont before eq
                """,true,true);
    }
}
