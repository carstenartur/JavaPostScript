package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;

class DeviceColorTest {
    private final Interpreter i=new Interpreter(1000);
    @Test void nativeComponentsAndConversion(){
        assertEquals(List.of(.1,.2,.3,.4),i.execute(".1 .2 .3 .4 setcmykcolor currentcmykcolor"));
        var rgb=i.execute(".1 .2 .3 .4 setcmykcolor currentrgbcolor");
        assertArrayEquals(new double[]{.5,.4,.3},rgb.stream().mapToDouble(Double::doubleValue).toArray(),1e-12);
        assertEquals(List.of(new Interpreter.Name("DeviceGray"),.5),i.executeObjects(".5 setgray currentcolorspace 0 get currentcolor"));
    }
    @Test void colorSpaceAndGraphicsRestore(){
        assertEquals(List.of(new Interpreter.Name("DeviceCMYK"),.1,.2,.3,.4),i.executeObjects("/DeviceCMYK setcolorspace .1 .2 .3 .4 setcolor gsave /DeviceRGB setcolorspace 1 0 0 setcolor grestore currentcolorspace 0 get currentcolor"));
        assertEquals(List.of(0.0,0.0,0.0,1.0),i.execute("[/DeviceCMYK] setcolorspace currentcolor"));
        assertThrows(IllegalArgumentException.class,()->i.execute("/Pattern setcolorspace 0 0 10 10 rectfill"));
    }
    @Test void cmykRaster(){
        var page=i.render("2 1 scale 2 1 8 [2 0 0 -1 0 1] <00FFFF00FFFF0000> false 4 colorimage");
        var image=new Java2DRenderer(1,2).render(page,new Viewport(0,0,2,1));
        assertArrayEquals(new int[]{0xffff0000,0xff0000ff},image.getRGB(0,0,2,1,null,0,2));
    }
}
