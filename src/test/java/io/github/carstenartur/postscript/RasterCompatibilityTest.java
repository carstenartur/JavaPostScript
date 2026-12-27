package io.github.carstenartur.postscript;
import io.github.carstenartur.document.font.TrueTypeGrid;
import io.github.carstenartur.document.font.TrueTypeControl;

import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RasterCompatibilityTest {
    @Test void wholeRealsKeepTheirTypeThroughContainersAndArithmetic(){
        assertEquals(List.of(true,true,true,true,true,true,true),new Interpreter(100000).executeObjects("""
            1.0 type /realtype eq 4 2 div type /realtype eq 1 1 add type /integertype eq
            2 cvr type /realtype eq [3.0] 0 get type /realtype eq
            1.0 1 eq << /x 2.0 >> /x get type /realtype eq
            """));
    }
    @Test void logarithmsRejectNonpositiveArguments(){
        for(String program:List.of("0 log","-1 ln","-2.0 log","0.0 ln")){
            var error=assertThrows(IllegalArgumentException.class,()->new Interpreter(100000).executeObjects(program));
            assertTrue(error.getMessage().startsWith("rangecheck"));
        }
    }
    @Test void wholeRealCannotBeUsedAsAnIntegerOperand(){
        for(String program:List.of("1.0 2 idiv","2 1.0 mod","1.0 array","2.0 1 bitshift","1 2.0 and")){
            var error=assertThrows(IllegalArgumentException.class,()->new Interpreter(100000).executeObjects(program));
            assertTrue(error.getMessage().startsWith("typecheck"),program);
        }
    }
    @Test void usecmapInheritsMappingsWithoutCopyingDictionaryKeys(){
        assertEquals(List.of(false),new Interpreter(100000).executeObjects("""
            /CIDInit /ProcSet findresource begin 15 dict begin begincmap
            /Identity-V usecmap endcmap currentdict /WMode known end end
            """));
    }
    @Test void cmapOperatorsBelongToTheirResource(){
        assertEquals(List.of(false,true),new Interpreter(100000).executeObjects("""
            systemdict /begincmap known /CIDInit /ProcSet findresource begin
            /begincmap where { pop true } { false } ifelse end
            """));
    }
    @Test void overridePreservesBothInheritedTailsAndConstantNotdef(){
        var index=new CMapIndex(List.of(new CMapIndex.Range(2,0,65535,-1,0,false)),
                List.of(new CMapIndex.Range(2,0,65535,9,0,true),
                        new CMapIndex.Range(2,20,90,200,0,false),
                        new CMapIndex.Range(2,30,50,5,1,false)),()->{});
        assertEquals(new CMapIndex.Code(209,0,2),index.decode("\0\035",0,()->{}));
        assertEquals(new CMapIndex.Code(7,1,2),index.decode("\0 ",0,()->{}));
        assertEquals(new CMapIndex.Code(231,0,2),index.decode("\0"+"3",0,()->{}));
        assertEquals(new CMapIndex.Code(9,0,2),index.decode("\0z",0,()->{}));
    }
    @Test void tiledPreviewHasNoSeamsAtTileBoundaries(){
        var renderer=new Java2DRenderer(1,40000,Java2DRenderer.StrokeCoverage.PREVIEW);
        var page=new Interpreter(100000).render("0 0 170 150 rectfill");
        var image=renderer.render(page,new Viewport(0,0,180,160));
        for(int y=11;y<159;y++)for(int x=1;x<169;x++)assertEquals(0xff000000,image.getRGB(x,y));
        assertEquals(0,image.getRGB(171,100));
    }
    @Test void reuseClearsPreviousPageAndRejectsAnIncompatibleBuffer(){
        var renderer=new Java2DRenderer(1,100);
        var viewport=new Viewport(0,0,10,10);
        var page=new GraphicsModel.Page(List.of());
        var buffer=renderer.render(page,viewport);
        buffer.setRGB(6,5,-1);
        assertSame(buffer,renderer.renderInto(page,viewport,buffer));
        assertEquals(0,buffer.getRGB(6,5));
        assertThrows(IllegalArgumentException.class,()->renderer.renderInto(page,viewport,
                new BufferedImage(10,10,BufferedImage.TYPE_INT_RGB)));
    }
    @Test void preparationCallsALocalFunctionAndRejectsTruncation(){
        byte[] font={0,0,(byte)176,0,44,(byte)177,0,64,68,45,(byte)176,0,43};
        assertArrayEquals(new int[]{64},TrueTypeControl.prepare(font,0,1,12,1000,2,8,10,3).values());
        assertNull(TrueTypeControl.prepare(font,0,1,12,1000,2,8,10,1));
        assertEquals(0,font[1]);
    }
    @Test void simpleGridFitIsIsolatedAndUnknownInstructionsDiscardAllChanges(){
        var controls=new TrueTypeControl.Prepared(new int[0],68);
        int[] x={6,16},y={3,4},ends={1};
        byte[] font={(byte)176,0,47,40};
        var fitted=TrueTypeGrid.fit(font,0,3,controls,10,.1,x,y,ends,20);
        assertEquals(10,fitted.x()[0],1e-8);
        assertNull(TrueTypeGrid.fit(font,0,4,controls,10,.1,x,y,ends,20));
        assertEquals(6,x[0]);
    }
    @Test void previewInterpolatesAdjacentTintSamples(){
        var preview=new Interpreter(100000,(name,text)->new GraphicsModel.Point(0,0),100000,100000,100000,null,null,null,null,
                Interpreter.MaskSampling.HONOR_HINT,new Interpreter.RasterDevice(0,0,1,595,842));
        String source="[/Separation /Ink /DeviceGray {2 mul cvi 2 div}] setcolorspace .5 setcolor currentgray";
        assertEquals(.25,preview.execute(source).getFirst(),.00001);
        assertEquals(.5,new Interpreter(100000).execute(source).getFirst(),.00001);
    }
    @Test void rgbStripsMatchWhiteCompositeWithFractionalOriginAndShortLastStrip() throws java.io.IOException {
        var page=new Interpreter(100000).render("1 0.25 0 setrgbcolor -2 6 4 2 rectfill 0 0 1 setrgbcolor 1 4 1 3 rectfill");
        var viewport=new Viewport(-2.25,2.25,6,6.25);
        for(var mode:Java2DRenderer.StrokeCoverage.values()){
            var image=new Java2DRenderer(2,156,mode).render(page,viewport);
            var expected=new java.io.ByteArrayOutputStream();
            for(int y=0;y<13;y++)for(int x=0;x<12;x++){
                var color=new java.awt.Color(image.getRGB(x,y),true);
                int alpha=color.getAlpha();
                for(int channel:List.of(color.getRed(),color.getGreen(),color.getBlue()))
                    expected.write(255-alpha+Math.round(channel*alpha/255f));
            }
            var renderer=new Java2DRenderer(2,36,mode);
            var actual=new java.io.ByteArrayOutputStream();
            renderer.writeRgb(page,viewport,3,156,actual);
            assertArrayEquals(expected.toByteArray(),actual.toByteArray(),mode.name());
        }
    }
    @Test void rgbLimitsApplyBeforeWritingAndIoFailuresPropagate(){
        var page=new Interpreter(1000).render("0 0 1 1 rectfill");
        var viewport=new Viewport(0,0,10,10);
        var renderer=new Java2DRenderer(1,20);
        var out=new java.io.ByteArrayOutputStream();
        for(int rows:List.of(0,-1,3,Integer.MAX_VALUE))
            assertThrows(IllegalArgumentException.class,()->renderer.writeRgb(page,viewport,rows,100,out));
        assertThrows(IllegalArgumentException.class,()->renderer.writeRgb(page,viewport,2,99,out));
        assertEquals(0,out.size());
        var closed=java.io.OutputStream.nullOutputStream();
        assertDoesNotThrow(closed::close);
        assertThrows(java.io.IOException.class,()->renderer.writeRgb(page,viewport,2,100,closed));
    }
    @Test void pdfCoordinatesKeepPlainDecimalSpelling(){
        var page=new Interpreter(1000).render("0.001 0.00001 moveto 10000000 -2.25 lineto stroke");
        var pdf=new io.github.carstenartur.postscript.render.PdfRenderer().render(page,new Viewport(0,0,10,10));
        assertTrue(new String(pdf,java.nio.charset.StandardCharsets.ISO_8859_1)
                .contains("0.001 0.00001 m\n10000000 -2.25 l\n"));
    }
}
