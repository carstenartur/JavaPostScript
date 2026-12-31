package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CopyPageModeTest {
    private final Interpreter legacy=new Interpreter(10_000);
    private final Interpreter level3=legacy.withCopyPageMode(Interpreter.CopyPageMode.ERASE_LEVEL_3);

    @Test void deviceCopiesPrecedeErasureAndTheOriginalInterpreterIsUnchanged(){
        String ps="<< /NumCopies 2 >> setpagedevice 1 1 2 2 rectfill copypage copypage 0 0 3 3 rectfill showpage";
        var expected=List.of(1,1,0,0,1,1);
        assertEquals(expected,sizes(level3.renderPages(ps)));
        assertEquals(expected,sizes(level3.renderPagesStreaming(ps)));
        var pages=new ArrayList<GraphicsModel.Page>();
        level3.renderPagesStreaming(ps,pages::add);
        assertEquals(expected,sizes(pages));
        assertEquals(List.of(1,1,1,1,2,2),sizes(legacy.renderPages(ps)));
    }

    @Test void copyingKeepsThePathAndGraphicsStateAndAddsNoTrailingPage(){
        String ps="3 setlinewidth 5 6 translate 1 2 moveto copypage currentlinewidth currentpoint 0 0 transform";
        for(var vm:List.of(legacy,level3)){
            assertEquals(List.of(3d,1d,2d,5d,6d),vm.execute(ps));
            assertEquals(List.of(1),sizes(vm.renderPages("1 1 2 2 rectfill copypage")));
        }
    }

    private static List<Integer> sizes(List<GraphicsModel.Page> pages){
        return pages.stream().map(p->p.drawings().size()).toList();
    }
}
