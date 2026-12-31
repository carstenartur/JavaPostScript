package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FontDirectorySemanticsTest {
    private static void both(int first,String source,Object... expected){
        for(int level=first;level<=3;level++){
            var vm=new Interpreter(200000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(expected),vm.executeObjects(source));
            assertEquals(List.of(expected),vm.executeStreaming(source));
        }
    }

    private static final String FACE="""
            7 dict dup begin /FontType 3 def /FontMatrix [1 0 0 1 0 0] def
            /Encoding 256 array def /FontBBox [0 0 3 4] def
            /BuildChar { pop pop 3 2 setcharwidth } def end definefont
            """;

    @Test void dictionaryKeysRetainIdentityAcrossMutation(){
        both(1,"/key 1 dict def key "+FACE+"""
                key /x 1 put FontDirectory key get eq
                FontDirectory 1 dict known
                """,true,false);
        both(2,"/key 1 dict def key "+FACE+"pop key undefinefont FontDirectory key known",false);
    }

    @Test void restoreRevealsANewGlobalDefinitionThroughAnOldReference(){
        both(2,"/view FontDirectory def save /Probe "+FACE+"pop true setglobal /Probe "+FACE+"""
                pop false setglobal restore view /Probe get GlobalFontDirectory /Probe get eq
                view FontDirectory eq
                """,true,true);
    }

    @Test void duplicateWidthsAreRejectedAndAnUncachedBuilderRunsTwice(){
        both(1,"/Probe "+FACE.replace("3 2 setcharwidth","3 2 setcharwidth 1 0 setcharwidth")+
                "setfont { (A) stringwidth } stopped { clear $error /errorname get /undefined eq } if",true);
        both(1,"/counted 0 def /Probe "+FACE.replace("3 2 setcharwidth",
                "/counted counted 1 add def counted 0 setcharwidth")+
                "setfont (AA) stringwidth counted",3d,0d,2d);
    }

    @Test void invalidSelectionKeepsTheCurrentFont(){
        both(1,"/Probe "+FACE+"""
                setfont { 1 dict setfont } stopped pop pop
                currentfont FontDirectory /Probe get eq
                """,true);
    }
}
