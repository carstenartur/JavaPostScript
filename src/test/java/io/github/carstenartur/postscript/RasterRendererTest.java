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
}
