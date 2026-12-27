package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;

class RasterRendererTest {
    @Test void rgbOrientationAndMaskOverlay(){
        var transform=new Matrix(1,0,0,-1,0,2);
        var rgb=new RasterImage(2,2,RasterImage.Format.RGB8,new byte[]{
            (byte)255,0,0,0,(byte)255,0,0,0,(byte)255,(byte)255,(byte)255,(byte)255},transform,4);
        var mask=new RasterImage(2,2,RasterImage.Format.MASK8,new byte[]{0,(byte)255,0,0},transform,4);
        var page=new Page(List.of(Drawing.image(rgb,new Color(0,0,0),null),
            Drawing.image(mask,new Color(0,0,0),null)));
        var image=new Java2DRenderer(1,4).render(page,new Viewport(0,0,2,2));
        assertEquals(0xffff0000,image.getRGB(0,0));
        assertEquals(0xff000000,image.getRGB(1,0));
        assertEquals(0xff0000ff,image.getRGB(0,1));
        assertEquals(0xffffffff,image.getRGB(1,1));
    }

    @Test void batchReusesDifferentShapesAndClearsEveryActivePixel(){
        var renderer=new Java2DRenderer(1,32);
        var batch=renderer.batch(16);
        var other=renderer.batch(16);
        var page=new Page(List.of());
        var first=batch.render(page,new Viewport(0,0,4,4));
        int[] storage=((java.awt.image.DataBufferInt)first.getRaster().getDataBuffer()).getData();
        java.util.Arrays.fill(storage,-1);
        var small=batch.render(page,new Viewport(0,0,3,2));
        assertEquals(java.awt.image.BufferedImage.TYPE_INT_ARGB,small.getType());
        assertSame(storage,((java.awt.image.DataBufferInt)small.getRaster().getDataBuffer()).getData());
        assertArrayEquals(new int[6],small.getRGB(0,0,3,2,null,0,3));
        var wide=new Viewport(0,0,8,2);
        var large=batch.render(page,new Viewport(0,0,8,4));
        large.setRGB(0,0,-1);
        var next=batch.render(page,wide);
        assertSame(storage,((java.awt.image.DataBufferInt)next.getRaster().getDataBuffer()).getData());
        assertArrayEquals(new int[16],storage);
        assertEquals(-1,large.getRGB(0,0));
        next.setRGB(0,0,-1);
        assertEquals(0,other.render(page,wide).getRGB(0,0));
        assertEquals(-1,next.getRGB(0,0));
        assertThrows(IllegalArgumentException.class,()->renderer.batch(0));
        assertThrows(IllegalArgumentException.class,()->renderer.batch(64).render(page,new Viewport(0,0,9,4)));
    }
}
