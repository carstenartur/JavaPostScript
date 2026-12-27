package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class DocumentRenderingTest {
    private static final String BITMAP="""
        42 << /FontType 3 /FontMatrix [1 0 0 1 0 0]
        /BuildChar {pop pop 3 0 0 0 1 1 setcachedevice
            2 2 true [2 0 0 -2 0 2] <8040> imagemask}
        >> definefont pop 42 findfont setfont
        """;
    @Test void moveReplacesOnlyAnEmptySubpath(){
        assertEquals(List.of(1d,2d,3d,4d,7d,8d),new Interpreter(1000).execute(
            "1 2 moveto 3 4 lineto 5 6 moveto 7 8 moveto {} {} {} {} pathforall"));
    }
    @Test void textAdvanceDoesNotGrowSavedPaths(){
        assertEquals(2,new Interpreter(100000).renderPagesStreaming(
            BITMAP+"0 0 moveto 2 {1000 {(A) show} repeat showpage 0 0 moveto} repeat").size());
    }
    @Test void stencilRetainsPlacementColorAndScale(){
        var marks=new Interpreter(10000).render(BITMAP+
            "0 0 moveto (A) show 1 0 0 setrgbcolor (A) show 2 2 scale (A) show").drawings();
        assertEquals(3,marks.size());
        assertEquals(3,marks.get(1).raster().imageToPage().e());
        assertEquals(1,marks.get(1).color().red());
        assertEquals(1,marks.get(2).raster().imageToPage().a());
    }
    @Test void previewAveragesStencilOnWhiteAndBlackCells(){
        var page=new Interpreter(10000).render(BITMAP+"0 0 moveto (A) show");
        var image=new Java2DRenderer(1,16,Java2DRenderer.StrokeCoverage.PREVIEW)
            .render(page,new Viewport(0,0,1,1));
        assertEquals(128,image.getRGB(0,0)>>>24);
    }
    @Test void nestedPatternBaseAndStandardErrorHandler(){
        assertEquals(List.of(1d),new Interpreter(1000).execute(
            "errordict /rangecheck get pop [/Pattern [/DeviceCMYK]] setcolorspace currentcolorspace 1 get /DeviceCMYK eq {1} {0} ifelse"));
    }
    @Test void viewsFollowOriginalAllocationAcrossNestedSaves(){
        var vm=new VmObjectLifetime();
        long outer=vm.checkpoint();
        var owner=vm.allocated(new Object());
        long inner=vm.checkpoint();
        var newer=vm.allocated(new Object());
        var view=vm.view(new Object(),owner);
        var alias=vm.view(new Object(),view);
        vm.discardAfter(inner);
        assertFalse(vm.newerThan(outer,newer));
        assertTrue(vm.newerThan(outer,alias));
        vm.discardAfter(outer);
        assertFalse(vm.newerThan(outer,view));
        assertFalse(vm.newerThan(outer,alias));
    }
}
