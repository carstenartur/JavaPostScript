package io.github.carstenartur.postscript;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;

class ImageOperatorTest {
    @Test void grayscaleImagePixels(){
        var page=new Interpreter(1000).renderStreaming("2 2 scale 2 2 8 [2 0 0 -2 0 2] <0055AAFF> image showpage");
        var image=new Java2DRenderer(1,4).render(page,new Viewport(0,0,2,2));
        assertArrayEquals(new int[]{0xff000000,0xff555555,0xffaaaaaa,0xffffffff},image.getRGB(0,0,2,2,null,0,2));
    }
    @Test void rejectsShortDataAndSingularMatrix(){
        var interpreter=new Interpreter(1000);
        assertThrows(IllegalArgumentException.class,()->interpreter.renderStreaming("2 2 8 [2 0 0 -2 0 2] <00> image"));
        assertThrows(IllegalArgumentException.class,()->interpreter.renderStreaming("1 1 8 [0 0 0 0 0 0] <00> image"));
    }
}
