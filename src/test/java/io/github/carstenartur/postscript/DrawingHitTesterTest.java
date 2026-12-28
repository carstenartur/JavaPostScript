package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static io.github.carstenartur.postscript.GraphicsModel.*;
import static org.junit.jupiter.api.Assertions.*;

class DrawingHitTesterTest {
    private static InspectionSession session(String source) {
        return new InspectionSession(new Interpreter(100000).inspect(source, 100000, 0, Set.of()));
    }

    @Test void topmostFirstAndNoHitsOutsideClip() {
        var view = session("0 0 30 30 rectfill 5 5 10 10 rectclip 0 0 40 40 rectfill");
        assertEquals(List.of(1, 0), view.at(9, 9, 1));
        assertEquals(List.of(0), view.at(3, 3, 1));
        assertTrue(view.at(35, 35, 1).isEmpty());
        assertEquals(1, view.selection(List.of(0)).drawings().size());
        assertThrows(IllegalArgumentException.class, () -> view.at(1, 1, 0));
    }

    @Test void sourceToRepeatedGraphicsAndBack() {
        String source = "/box { 0 0 5 5 rectfill } bind def 3 { box 10 0 translate } repeat";
        var view = session(source);
        assertEquals(3, view.size());
        assertEquals(List.of(0, 1, 2), view.from(source.indexOf("rectfill")));
        assertEquals(List.of(0, 1, 2), view.from(source.lastIndexOf("box")));
        assertTrue(view.from(-1).isEmpty());
        assertEquals(List.of(2), view.at(23, 3, 1));
        assertEquals(source.indexOf("rectfill"), view.origin(2).offset());
    }

    @Test void transformedStrokeAndHoles() {
        var view = session("2 2 scale 2 setlinewidth 10 10 20 20 rectstroke");
        assertEquals(List.of(0), view.at(21, 40, 1));
        assertTrue(view.at(40, 40, 1).isEmpty());
        var ring = session("0 0 20 0 360 arc closepath 10 0 moveto 0 0 10 0 360 arc eofill");
        assertTrue(ring.at(0, 0, 1).isEmpty());
        assertEquals(List.of(0), ring.at(15, 0, 1));
    }

    @Test void singularRasterPlacementHasNoArea() {
        var collapsed = new Matrix(1, 2, 2, 4, 0, 0);
        var raster = new RasterImage(1, 1, RasterImage.Format.GRAY8, new byte[]{42}, collapsed, 1);
        var drawing = Drawing.image(raster, new Color(0, 0, 0), null);
        assertTrue(DrawingHitTester.at(new Page(List.of(drawing)), new Point(1, 2), 1).isEmpty());
    }

    @Test void transparentSamplesAndHairlines() {
        var raster = new RasterImage(2, 1, RasterImage.Format.MASK8, new byte[]{0, -1}, Matrix.identity(), 2);
        var page = new Page(List.of(Drawing.image(raster, new Color(0, 0, 0), null)));
        assertTrue(DrawingHitTester.at(page, new Point(.5, .5), 1).isEmpty());
        assertEquals(List.of(0), DrawingHitTester.at(page, new Point(1.5, .5), 1));
        var hairline = session("0 setlinewidth 0 0 moveto 20 0 lineto stroke");
        assertTrue(hairline.at(10, .75, 1).isEmpty());
        assertEquals(List.of(0), hairline.at(10, .75, 2));
    }
}
