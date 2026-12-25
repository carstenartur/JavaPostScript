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
    @Test void packedRowsAndTwelveBitSamples(){
        var interpreter=new Interpreter(1000);
        var page=interpreter.renderStreaming("3 2 1 [1 0 0 1 0 0] <A040> image");
        assertArrayEquals(new byte[]{(byte)255,0,(byte)255,0,(byte)255,0},page.drawings().getFirst().raster().samples());
        var twelve=interpreter.renderStreaming("2 1 12 [1 0 0 1 0 0] <000FFF> image");
        assertArrayEquals(new byte[]{0,(byte)255},twelve.drawings().getFirst().raster().samples());
        var two=interpreter.renderStreaming("4 1 2 [1 0 0 1 0 0] <1B> image");
        assertArrayEquals(new byte[]{0,85,(byte)170,(byte)255},two.drawings().getFirst().raster().samples());
        var four=interpreter.renderStreaming("2 1 4 [1 0 0 1 0 0] <5A> image");
        assertArrayEquals(new byte[]{85,(byte)170},four.drawings().getFirst().raster().samples());
    }
    @Test void rgbAndMaskPixels(){
        var interpreter=new Interpreter(1000);
        var page=interpreter.renderStreaming("2 2 scale 2 2 8 [2 0 0 -2 0 2] <FF000000FF000000FFFFFFFF> false 3 colorimage 0 setgray 2 2 true [2 0 0 -2 0 2] <4000> imagemask");
        var image=new Java2DRenderer(1,4).render(page,new Viewport(0,0,2,2));
        assertArrayEquals(new int[]{0xffff0000,0xff000000,0xff0000ff,0xffffffff},image.getRGB(0,0,2,2,null,0,2));
    }
    @Test void procedureChunksAndCurrentfile(){
        var interpreter=new Interpreter(1000);
        var page=interpreter.renderStreaming("2 2 8 [1 0 0 1 0 0] {<0055>} image");
        assertArrayEquals(new byte[]{0,85,0,85},page.drawings().getFirst().raster().samples());
        var streamed=interpreter.renderStreaming("/buf 2 string def 2 2 8 [1 0 0 1 0 0] {currentfile buf readhexstring pop} image\n0055AAFF\nshowpage");
        assertArrayEquals(new byte[]{0,85,(byte)170,(byte)255},streamed.drawings().getFirst().raster().samples());
        assertThrows(IllegalArgumentException.class,()->interpreter.renderStreaming("1 1 8 [1 0 0 1 0 0] {()} image"));
    }
    @Test void svgEmbeddedPng() throws java.io.IOException {
        var page=new Interpreter(1000).renderStreaming("2 2 8 [1 0 0 1 0 0] <0055AAFF> image");
        String svg=new io.github.carstenartur.postscript.render.SvgRenderer().render(page,new Viewport(0,0,2,2));
        String marker="data:image/png;base64,";
        int start=svg.indexOf(marker);
        assertTrue(start>=0);
        start+=marker.length();
        byte[] png=java.util.Base64.getDecoder().decode(svg.substring(start,svg.indexOf('"',start)));
        var image=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
        assertNotNull(image);
        assertArrayEquals(new int[]{0xff000000,0xff555555,0xffaaaaaa,0xffffffff},image.getRGB(0,0,2,2,null,0,2));
    }
    @Test void independentImageLimits(){
        FontMetricsProvider fonts=(name,text)->{throw new UnsupportedOperationException();};
        String source="2 2 8 [1 0 0 1 0 0] <0055AAFF> image";
        assertThrows(IllegalArgumentException.class,()->new Interpreter(1000,fonts,1000,3,4).renderStreaming(source));
        assertThrows(IllegalArgumentException.class,()->new Interpreter(1000,fonts,1000,4,3).renderStreaming(source));
        assertThrows(IllegalArgumentException.class,()->new Interpreter(1000,fonts,10,4,4).renderStreaming(source));
        assertEquals(4,new Interpreter(1000,fonts,1000,4,4).renderStreaming(source).drawings().getFirst().raster().samples().length);
        String large="%"+ "x".repeat(1_000_000)+"\n1";
        assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeStreaming(large));
        assertEquals(java.util.List.of(1.0),new Interpreter(1000,fonts,1_000_010,4,4).executeStreaming(large));
    }
    @Test void maskPolarity(){
        var interpreter=new Interpreter(1000);
        var page=interpreter.renderStreaming("2 1 false [1 0 0 1 0 0] <80> imagemask");
        assertArrayEquals(new byte[]{0,(byte)255},page.drawings().getFirst().raster().samples());
    }
    @Test void rejectsShortDataAndSingularMatrix(){
        var interpreter=new Interpreter(1000);
        assertThrows(IllegalArgumentException.class,()->interpreter.renderStreaming("2 2 8 [2 0 0 -2 0 2] <00> image"));
        assertThrows(IllegalArgumentException.class,()->interpreter.renderStreaming("1 1 8 [0 0 0 0 0 0] <00> image"));
    }
}
