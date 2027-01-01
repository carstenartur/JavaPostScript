package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.ChameleonFont.*;
import io.github.carstenartur.postscript.GraphicsModel.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import static io.github.carstenartur.postscript.ChameleonFixtures.*;
import static io.github.carstenartur.postscript.ChameleonFont.Step.*;
import static org.junit.jupiter.api.Assertions.*;

class ChameleonFontTest {
    private static final Runnable NOOP=()->{};
    private static final Control ZERO=new Control(0,0,List.of());

    @Test void sharedMasterProducesIndependentFacesAndStableIndices(){
        var master=master();
        var thin=new ChameleonFont(master,regular());
        var heavy=new ChameleonFont(master,bold());
        assertEquals(List.of(".notdef","A","B","space"),thin.glyphNames());
        assertEquals(thin.glyphNames(),heavy.glyphNames());
        assertEquals(List.of(0d,0d,450d,700d),thin.bbox());
        assertEquals(List.of(0d,0d,600d,700d),heavy.bbox());
        assertEquals(new Point(700,0),heavy.glyph(1,false,NOOP).advance());
        assertEquals(new Point(500,0),thin.glyph(1,false,NOOP).advance());
        assertEquals(List.of(new Move(new Point(0,0)),new Line(new Point(600,0)),
                new Line(new Point(300,700)),new Close()),heavy.glyph(1,true,NOOP).path());
        assertEquals(new Line(new Point(200,700)),thin.glyph(1,true,NOOP).path().get(2));
        assertEquals(new Point(300,0),thin.glyph(0,true,NOOP).advance());
        assertEquals(new Point(250,0),heavy.glyph(3,true,NOOP).advance());
        assertTrue(heavy.glyph(3,true,NOOP).path().isEmpty());
    }

    @Test void offCurvePointsInterpolateByOrdinalBetweenExplicitAnchors(){
        var font=new ChameleonFont(master(),bold());
        var metrics=font.glyph(2,false,NOOP);
        assertTrue(metrics.path().isEmpty());
        assertEquals(new Point(650,0),metrics.advance());
        var glyph=font.glyph(2,true,NOOP);
        assertEquals(metrics.advance(),glyph.advance());
        // 90 units in three intervals. The reverse side uses the opposite sequence.
        assertEquals(List.of(new Move(new Point(0,0)),new Line(new Point(0,600)),
                new Curve(new Point(270,600),new Point(510,500),new Point(540,300)),
                new Curve(new Point(510,100),new Point(270,0),new Point(0,0)),
                new Close()),glyph.path());
    }

    private static Descriptor descriptor(List<Double> design){
        return new Descriptor("Test","Synthetic",design,Map.of(".notdef",0),Map.of(),Map.of());
    }

    private static ChameleonFont instance(Shape shape){
        return new ChameleonFont(new Master("Test",3,List.of(shape)),descriptor(List.of(0.5,99d,0.25)));
    }

    @Test void localMapSelectsAxesAndTheOriginDoesNotTranslateTheAdvance(){
        var offsets=List.of(new Point(0,-12),new Point(20,0));
        var origin=new Control(0,2,offsets);
        var advance=new Control(500,3,offsets);
        var outline=new Contour(List.of(new Control(100,200,offsets),new Control(150,0,List.of())),List.of(LINE));
        var font=instance(new Shape(List.of(2,0),origin,advance,List.of(outline)));
        // Delta = (10,-3). One anchor moves the entire contour, including the origin here.
        var glyph=font.glyph(0,true,NOOP);
        assertEquals(new Point(510,0),glyph.advance());
        assertEquals(List.of(new Move(new Point(100,198)),new Line(new Point(150,-2)),new Close()),glyph.path());
        assertEquals(List.of(100d,-2d,150d,198d),font.bbox());
    }

    @Test void eachContourWrapsIndependentlyAndUnmarkedContoursRemainFixed(){
        var first=new Control(10,0,List.of(new Point(0,0)));
        var last=new Control(10,10,List.of(new Point(120,12)));
        var free=new Control(0,10,List.of());
        var contour=new Contour(List.of(ZERO,first,last,free),List.of(LINE,LINE,LINE));
        var fixed=new Contour(List.of(ZERO,free),List.of(LINE));
        var font=instance(new Shape(List.of(0),ZERO,ZERO,List.of(contour,fixed)));
        assertEquals(List.of(new Move(new Point(20,2)),new Line(new Point(10,0)),
                new Line(new Point(70,16)),new Line(new Point(40,14)),new Close(),
                new Move(new Point(0,0)),new Line(new Point(0,10)),new Close()),font.glyph(0,true,NOOP).path());
    }

    @Test void descriptorCanSelectAnotherShapeAndAliasWithIndependentWidths(){
        var selected=new Descriptor("Prism","Alternate",List.of(0d,0d),
                Map.of(".notdef",0,"A",2,"alt",2),Map.of(65,"A"),Map.of("alt",900d));
        var font=new ChameleonFont(master(),selected);
        assertEquals(14,font.fontType());
        assertEquals(selected,font.descriptor());
        assertEquals(new ChameleonFont(master(),regular()).glyph(2,true,NOOP),font.glyph(1,true,NOOP));
        assertEquals(font.glyph(1,true,NOOP).path(),font.glyph(2,true,NOOP).path());
        assertEquals(new Point(900,0),font.glyph(2,false,NOOP).advance());
    }

    @Test void dataIsCopiedBeforeUseAndWhitespaceHasZeroBounds(){
        var design=new ArrayList<>(List.of(0d,0d));
        var choices=new HashMap<>(Map.of(".notdef",3));
        var d=new Descriptor("Prism","Empty",design,choices,Map.of(),Map.of());
        design.clear();
        choices.clear();
        var font=new ChameleonFont(master(),d);
        assertEquals(List.of(0d,0d,0d,0d),font.bbox());
        assertThrows(UnsupportedOperationException.class,()->font.glyphNames().clear());
        assertThrows(UnsupportedOperationException.class,()->font.bbox().clear());
        assertThrows(UnsupportedOperationException.class,()->d.glyphs().clear());
        assertThrows(UnsupportedOperationException.class,()->master().shapes().get(1).contours().clear());
    }

    private static void invalid(Executable action){
        assertTrue(assertThrows(IllegalArgumentException.class,action).getMessage().startsWith("invalidfont"));
    }

    @Test void inconsistentMastersAndInvalidCoordinatesFailBeforeDrawing(){
        invalid(()->new Master("Prism",1,master().shapes()));
        invalid(()->new Master("Prism",257,List.of()));
        invalid(()->new Contour(List.of(ZERO,ZERO),List.of(CUBIC)));
        invalid(()->new Shape(List.of(-1),ZERO,ZERO,List.of()));
        invalid(()->new Shape(List.of(0,0),ZERO,ZERO,List.of()));
        var oneAxis=new Control(0,0,List.of(new Point(1,1)));
        invalid(()->new Shape(List.of(0,1),ZERO,oneAxis,List.of()));
        invalid(()->new Control(Double.NaN,0,List.of()));
        invalid(()->new Control(0,0,List.of(new Point(0,Double.NEGATIVE_INFINITY))));
        invalid(()->new ChameleonFont(master(),descriptor(List.of(0d,0d))));
        invalid(()->new ChameleonFont(master(),new Descriptor("Prism","Bad",List.of(Double.MAX_VALUE,0d),
                regular().glyphs(),Map.of(),Map.of())));
    }

    @Test void unknownNamesAndOutOfRangeReferencesAreRejected(){
        invalid(()->descriptor(List.of(Double.NaN)));
        invalid(()->new Descriptor("Prism","Bad Name",List.of(),Map.of(".notdef",0),Map.of(),Map.of()));
        invalid(()->new Descriptor("Prism","Bad",List.of(),Map.of(".notdef",-1),Map.of(),Map.of()));
        invalid(()->new Descriptor("Prism","Bad",List.of(),Map.of("A",0),Map.of(),Map.of()));
        invalid(()->new Descriptor("Prism","Bad",List.of(),regular().glyphs(),Map.of(256,"A"),Map.of()));
        invalid(()->new Descriptor("Prism","Bad",List.of(),regular().glyphs(),Map.of(1,"C"),Map.of()));
        invalid(()->new Descriptor("Prism","Bad",List.of(),regular().glyphs(),Map.of(),Map.of("C",1d)));
        invalid(()->new ChameleonFont(master(),new Descriptor("Prism","Bad",List.of(0d,0d),
                Map.of(".notdef",4),Map.of(),Map.of())));
        var font=new ChameleonFont(master(),regular());
        invalid(()->font.glyph(-1,true,NOOP));
        invalid(()->font.glyph(4,false,NOOP));
    }

    @Test void callersCanInterruptBoundsTraversalAndGlyphEvaluation(){
        var font=new ChameleonFont(master(),bold());
        Runnable stop=()->{throw new IllegalStateException("budget");};
        assertThrows(IllegalStateException.class,()->new ChameleonFont(master(),bold(),stop));
        assertThrows(IllegalStateException.class,()->font.glyph(1,false,stop));
        int[] left={4};
        assertThrows(IllegalStateException.class,()->font.glyph(2,true,()->{if(--left[0]==0)stop.run();}));
        assertEquals(0,left[0]);
    }
}
