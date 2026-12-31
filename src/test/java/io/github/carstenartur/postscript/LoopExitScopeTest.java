package io.github.carstenartur.postscript;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** PLRM §8.2, exit. Exercise dynamic loop boundaries and both source readers. */
class LoopExitScopeTest {
    private static final FontMetricsProvider METRICS=new FontMetricsProvider(){
        @Override public GraphicsModel.Point advance(String name,String text){
            return new GraphicsModel.Point(500*text.length(),0);
        }
        @Override public List<GraphicsModel.Segment> outline(String name,String text){return List.of();}
    };
    private static void both(int first,String ps,Object... expected) {
        for(int level=first;level<=3;level++){
            var files=new VirtualFileSystem(Map.of(
                    "escape","exit".getBytes(StandardCharsets.US_ASCII),
                    "inner","{ 9 exit } loop".getBytes(StandardCharsets.US_ASCII)),Set.of(),128);
            var vm=new Interpreter(100000,METRICS,100000,1000,1000,null,null,files)
                    .withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(expected),vm.executeObjects(ps),ps);
            assertEquals(List.of(expected),vm.executeStreaming(ps),ps);
        }
    }

    @Test void stoppedPreventsEscapeAndRestoresOuterLoop(){
        both(1,"""
                /leave { exit } def
                2 { { leave } stopped $error /errorname get /invalidexit eq
                    $error /command get /exit load eq exit 99 } repeat 17
                """,true,true,true,17d);
        both(1,"2 { { { 1 exit } loop } stopped exit 99 } repeat 3",1d,false,3d);
        both(1,"2 { { stop } stopped exit 99 } repeat 4",true,4d);
    }

    @Test void runPreventsEscapeButAllowsItsOwnLoops(){
        both(1,"""
                { 1 { (escape) run 99 } repeat } stopped
                { clear $error /errorname get /invalidexit eq $error /command get /exit load eq }
                { false } ifelse
                """,true,true);
        both(1,"2 { (inner) run exit 99 } repeat 3",9d,3d);
    }

    @Test void fileNamesExitTheEnumeration(){
        both(2,"2 { (*) { pop 1 exit } 20 string filenameforall 2 } repeat",1d,2d,1d,2d);
    }

    @Test void textCallbacksExitTheTextOperator(){
        String setup="/Courier findfont 10 scalefont setfont 0 0 moveto ";
        both(1,setup+"2 { { pop pop 1 exit } (abc) kshow 2 } repeat",1d,2d,1d,2d);
        both(2,setup+"2 { { pop pop pop 1 exit } (abc) cshow 2 } repeat",1d,2d,1d,2d);
    }

    @Test void innermostIterationLeavesOperandsAndDictionaries(){
        both(1,"2 { 1 1 3 { 1 dict begin /a 7 def exit } for a end 3 } repeat",1d,7d,3d,1d,7d,3d);
        both(1,"2 { [5 6] { exit } forall 3 } repeat",5d,3d,5d,3d);
        both(1,"newpath 2 5 moveto 3 6 lineto {exit} {} {} {} pathforall",2d,5d);
        both(2,"0 (*) { pop 1 add exit } 64 string /ColorSpaceFamily resourceforall",1d);
    }
}
