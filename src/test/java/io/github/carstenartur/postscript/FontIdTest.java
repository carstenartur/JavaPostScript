package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** PLRM Table 5.2 and §8.2, definefont and type. */
class FontIdTest {
    private static final String BUILD="""
            dict dup begin /FontType 3 def /FontMatrix [1 0 0 1 0 0] def
            /Encoding StandardEncoding def /FontBBox [0 0 1 1] def
            /BuildChar {pop pop 1 0 setcharwidth} def end
            """;

    private static void both(int level,String source) {
        var vm=new Interpreter(100_000).withLanguageLevel(LanguageLevel.of(level));
        assertEquals(List.of(true),vm.executeObjects(source));
        assertEquals(List.of(true),vm.executeStreaming(source));
    }

    @Test void levelOneNeedsSpaceForANewIdentifier() {
        for (String error:List.of("dictfull","invalidfont")) {
            String font=error.equals("dictfull")?"5 "+BUILD:"6 "+BUILD+"dup /FID 1 put ";
            both(1,"{ /New "+font+"definefont } stopped { clear $error /errorname get /"+error+
                    " eq FontDirectory /New known not and } { false } ifelse");
        }
    }

    @Test void restoreUndoesRegistrationOfAnOlderDictionary() {
        for (int level=1;level<=3;level++) {
            both(level,"/draft 6 "+BUILD+"def save /New draft definefont pop restore "+
                    "draft /FID known not draft wcheck and FontDirectory /New known not and "+
                    "/Again draft definefont /FID get type /fonttype eq and");
        }
    }
}
