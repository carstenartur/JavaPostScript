package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TextPositioningTest {
    private static void both(int first,String ps,Object... expected){
        for(int level=first;level<=3;level++){
            var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(expected),vm.executeObjects(ps),ps);
            assertEquals(List.of(expected),vm.executeStreaming(ps),ps);
        }
    }

    private static final String FACE="""
            /Face 7 dict dup begin /FontType 3 def /FontMatrix [1 0 0 1 0 0] def
            /Encoding 256 array def /FontBBox [0 0 3 4] def
            /BuildChar { pop pop 3 2 setcharwidth } def end definefont setfont
            """;

    @Test void initialFontMatchesExplicitSelection(){
        both(1,"(A) stringwidth currentfont setfont (A) stringwidth",0d,0d,0d,0d);
    }

    @Test void displacedTextUsesOnePairPerCharacter(){
        both(2,FACE+"""
                0 0 moveto (AB) <953000043fc0000040000000bf000000c0800000> xyshow currentpoint
                0 0 moveto (AB) <95b004000000c03f00000040000000bf000080c0> xyshow currentpoint
                """,1d,-2d,1d,-2d);
    }

    @Test void insufficientOrInaccessibleOffsetsLeaveThePointUntouched(){
        for(String target:List.of("[1 2 3]","[1 2 3 4] noaccess","[1 2 3 false]","<95200004>")){
            both(2,FACE+"4 5 moveto { (AB) "+target+" xyshow } stopped { clear currentpoint } if",4d,5d);
        }
    }

    @Test void builderCannotChangeAlreadyReadOffsets(){
        both(2,"/delta [2 5] def "+FACE.replace("3 2 setcharwidth","delta 1 9 put 3 2 setcharwidth")+
                "1 2 moveto (AB) delta xshow currentpoint delta 1 get",8d,2d,9d);
    }
}
