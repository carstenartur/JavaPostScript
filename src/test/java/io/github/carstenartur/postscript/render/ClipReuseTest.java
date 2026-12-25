package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.Interpreter;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ClipReuseTest {
    @Test void repeatedClipAndRestore(){
        var page=new Interpreter(10000).render("""
            1 0 0 setrgbcolor 0 0 20 20 rectfill
            gsave
            0 0 10 20 rectclip
            0 1 0 setrgbcolor 0 0 20 20 rectfill
            0 0 1 setrgbcolor 0 0 20 10 rectfill
            gsave
            0 0 5 20 rectclip
            1 1 0 setrgbcolor 0 0 20 20 rectfill
            grestore
            1 0 1 setrgbcolor 5 10 5 10 rectfill
            grestore
            0 1 1 setrgbcolor 15 0 5 20 rectfill
            """);
        var image=new Java2DRenderer(1,1000).render(page,new Viewport(0,0,20,20));
        assertEquals(0xffffff00,image.getRGB(2,2));
        assertEquals(0xffff00ff,image.getRGB(7,2));
        assertEquals(0xff0000ff,image.getRGB(7,17));
        assertEquals(0xffff0000,image.getRGB(12,2));
        assertEquals(0xff00ffff,image.getRGB(17,2));
    }
}
