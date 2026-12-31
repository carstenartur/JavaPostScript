package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Synthetic probes for PLRM §§4.5–4.6 and 8.2. */
class UserPathHitTest {
    private static void both(Interpreter vm,String program,Object... result){
        assertEquals(List.of(result),vm.executeStreaming(program));
        assertEquals(List.of(result),vm.executeObjects(program));
    }
    @Test void devicePixelOverlapUsesTheRasterGridAndIgnoresClipping(){
        String path="""
                5 5 1 1 rectclip
                .1 .1 moveto .2 .1 lineto .2 .2 lineto .1 .2 lineto closepath
                .4 .4 infill .8 .8 infill currentpoint
                """;
        var device=new Interpreter.RasterDevice(0,0,2,20,20);
        for(int level=2;level<=3;level++){
            var profile=LanguageLevel.of(level);
            var raster=new Interpreter(100000,new PortableTrueType(),1000000,1000000,1000000,
                    null,null,null,null,Interpreter.MaskSampling.HONOR_HINT,device).withLanguageLevel(profile);
            both(raster,path,true,false,.1,.1);
            both(new Interpreter(100000).withLanguageLevel(profile),path,false,false,.1,.1);
        }
    }

    @Test void cacheKeysSnapshotBothBinaryStringsAndLimitsDoNotEvictExistingPaths(){
        both(new Interpreter(100000).withLanguageLevel(LanguageLevel.LEVEL_3),"""
                /nums <9520000A 0000 0000 0014 0014 0000 0000 000A 0000 000A 000A> def
                /ops <0B000103030A> def /p [nums ops] def
                7 3 p inufill
                nums 19 9 put 7 3 p inufill
                ops 3 12 put mark { 7 3 p inufill } stopped {cleartomark $error /errorname get} if
                currentsystemparams /CurUPathCache get dup 0 gt exch
                mark 0 setucacheparams currentsystemparams /CurUPathCache get eq
                """,true,false,new Interpreter.Name("typecheck"),true,true);
    }
}
