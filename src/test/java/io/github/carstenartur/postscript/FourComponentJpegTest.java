package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DDctDecoder;
import java.util.Base64;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FourComponentJpegTest {
    // Self-generated uniform 8x8 Adobe CMYK (Pillow) and YCCK (ImageMagick).
    public static final String CMYK="/9j/7gAOQWRvYmUAZAAAAAAA/9sAQwABAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEB/8AAFAgACAAIBEMRAE0RAFkRAEsRAP/EAB8AAAEFAQEBAQEBAAAAAAAAAAABAgMEBQYHCAkKC//EALUQAAIBAwMCBAMFBQQEAAABfQECAwAEEQUSITFBBhNRYQcicRQygZGhCCNCscEVUtHwJDNicoIJChYXGBkaJSYnKCkqNDU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6g4SFhoeIiYqSk5SVlpeYmZqio6Slpqeoqaqys7S1tre4ubrCw8TFxsfIycrS09TV1tfY2drh4uPk5ebn6Onq8fLz9PX29/j5+v/aAA4EQwBNAFkASwAAPwD+6iv6GKx6/kXr/9k=";
    public static final String YCCK="/9j/7gAOQWRvYmUAZAAAAAAC/9sAQwADAgICAgIDAgICAwMDAwQGBAQEBAQIBgYFBgkICgoJCAkJCgwPDAoLDgsJCQ0RDQ4PEBAREAoMEhMSEBMPEBAQ/9sAQwEDAwMEAwQIBAQIEAsJCxAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQ/8AAFAgACAAIBAERAAIRAQMRAQQRAP/EABQAAQAAAAAAAAAAAAAAAAAAAAj/xAAUEAEAAAAAAAAAAAAAAAAAAAAA/8QAFQEBAQAAAAAAAAAAAAAAAAAABgf/xAAUEQEAAAAAAAAAAAAAAAAAAAAA/9oADgQBAAIRAxEEAAA/ACIqoEGT/9k=";
    @Test void decodeInkSamples(){
        for(var decoder:new DctDecoder[]{new Java2DDctDecoder(),new PortableJpegDecoder()}){
        for(int transform:new int[]{-1,0,1}){
            byte[] cmyk=decoder.decode(Base64.getDecoder().decode(CMYK),8,8,4,transform);
            byte[] ycck=decoder.decode(Base64.getDecoder().decode(YCCK),8,8,4,transform);
            for(int i=0;i<64;i++){
                int[] a={245,195,125,35},b={229,192,140,51};
                for(int c=0;c<4;c++){assertEquals(a[c],cmyk[4*i+c]&255);assertEquals(b[c],ycck[4*i+c]&255,1);}
            }
        }
    }
    }
    @Test void interpreterFilterAndBounds(){
        var i=new Interpreter(10000,(name,text)->new GraphicsModel.Point(0,0),10000,1000,64,new Java2DDctDecoder());
        String ps="8 8 8 [8 0 0 -8 0 8] <"+HexFormat.of().formatHex(Base64.getDecoder().decode(CMYK))+"> /DCTDecode filter false 4 colorimage";
        var raster=i.renderStreaming(ps).drawings().getFirst().raster();
        assertEquals(RasterImage.Format.CMYK8,raster.format());assertEquals(245,raster.sample(0,0,0));
        assertThrows(IllegalArgumentException.class,()->new Interpreter(10000,(name,text)->new GraphicsModel.Point(0,0),10000,1000,63,new Java2DDctDecoder()).renderStreaming(ps));
    }
}
