package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GraphicsBoundaryTest {
    private static void both(String source,Object... expected){
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(200000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(expected),vm.executeObjects(source));
            assertEquals(List.of(expected),vm.executeStreaming(source));
        }
    }

    @Test void noSavedFrameLeavesAnUnencapsulatedJobAlone(){
        both("3 setlinewidth grestore currentlinewidth",3d);
    }

    @Test void graphicsLimitIsRecoverableAndDoesNotLoseAFrame(){
        both("""
            2 setlinewidth 128 { gsave } repeat 3 setlinewidth
            { gsave } stopped $error /errorname get /limitcheck eq
            currentlinewidth 128 { grestore } repeat currentlinewidth
            """,true,true,3d,2d);
    }

    @Test void nestedSaveBoundariesRemainAvailableUntilVmRestore(){
        both("""
            2 setlinewidth save 3 setlinewidth save 4 setlinewidth
            grestore currentlinewidth 3 eq exch restore
            grestore currentlinewidth 2 eq 3 -1 roll restore
            """,true,true);
    }

    @Test void currentDashRetainsItsArrayWhilePaintingUsesASnapshot(){
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(10000).withLanguageLevel(LanguageLevel.of(level));
            var source="/d [2 3] def d 0 setdash d 0 7 put ";
            assertEquals(List.of(true,7d),vm.executeObjects(source+"currentdash pop dup d eq exch 0 get"));
            assertEquals(List.of(2d,3d),vm.render(source+"1 2 moveto 10 2 lineto stroke").drawings().getFirst().dash());
        }
    }
}
