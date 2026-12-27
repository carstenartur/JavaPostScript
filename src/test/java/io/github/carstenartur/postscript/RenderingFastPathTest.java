package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RenderingFastPathTest {
    @Test void unprofiledCmykSaturatesAfterAddingBlack(){
        byte[] source={0,1,-1,0, 0,1,-1,1, 0,1,-1,-1, -128,64,32,64};
        var image=new RasterImage(2,2,RasterImage.Format.CMYK8,source,GraphicsModel.Matrix.identity(),4);
        int[] pixels=new int[4];
        image.copyArgb(pixels,0);
        assertArrayEquals(new int[]{0xfffffe00,0xfffefd00,0xff000000,0xff3f7f9f},pixels);
    }

    @Test void everyFormatMatchesSampleAccess() {
        var random=new Random(215);
        for(var format:RasterImage.Format.values()){
            byte[] data=new byte[51*format.components()];
            random.nextBytes(data);
            var image=new RasterImage(17,3,format,data,GraphicsModel.Matrix.identity(),51);
            int[] pixels=new int[52];
            image.copyArgb(pixels,0xff123456);
            for(int i=0;i<51;i++){
                int x=i%17,y=i/17;
                int alpha=switch(format){
                    case MASK8 -> image.sample(x,y,0);
                    case RGBA8 -> image.sample(x,y,3);
                    default -> 255;
                };
                int rgb=format==RasterImage.Format.MASK8?0x123456:image.rgb(x,y);
                assertEquals((alpha<<24)|rgb,pixels[i],format.name());
            }
            assertEquals(0,pixels[51]);
            assertThrows(IndexOutOfBoundsException.class,()->image.copyArgb(new int[50],0));
        }
    }

    @Test void orderedDeliveryWithPartialLastBatch() throws Exception {
        var interpreter=new Interpreter(1000);
        var pages=List.of(interpreter.render("1 0 0 setrgbcolor 0 0 4 4 rectfill"),
                interpreter.render(""),interpreter.render("0 0 4 4 rectfill"));
        var viewport=new Viewport(0,0,4,4);
        var renderer=new Java2DRenderer(1,16);
        var actual=new ArrayList<Integer>();
        var caller=Thread.currentThread();
        renderer.renderPages(pages,viewport,2,image->{
            assertSame(caller,Thread.currentThread());
            actual.add(image.getRGB(1,1));
        });
        assertEquals(List.of(0xffff0000,0,0xff000000),actual);
        assertThrows(IllegalArgumentException.class,()->renderer.renderPages(pages,viewport,0,image->fail()));
        assertThrows(java.util.concurrent.ExecutionException.class,()->
                renderer.renderPages(pages,new Viewport(0,0,5,5),2,image->fail()));
    }

    @Test void collidingSpellingsDoNotFreezeBindings() {
        var interpreter=new Interpreter(1000);
        assertEquals(List.of(1d,2d,3d,1d),interpreter.execute(
                "/Aa 1 def /BB 2 def Aa BB 2 dict begin /Aa 3 def Aa end Aa"));
    }
}
