package io.github.carstenartur.postscript;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import javax.imageio.ImageIO;
import io.github.carstenartur.postscript.render.Java2DDctDecoder;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DctDecodeTest {
    private static byte[] jpeg(int type) throws Exception {
        var image=new BufferedImage(12,7,type);
        for(int y=0;y<7;y++)for(int x=0;x<12;x++)image.setRGB(x,y,0xff000000|((x*20)<<16)|((y*30)<<8)|80);
        var out=new ByteArrayOutputStream();assertTrue(ImageIO.write(image,"JPEG",out));return out.toByteArray();
    }
    private Interpreter interpreter(int maxPixels){return new Interpreter(100000,new Java2DFontMetrics(),100000,100000,maxPixels,new Java2DDctDecoder());}
    @Test void grayscaleAndRgb() throws Exception {
        for(int type:new int[]{BufferedImage.TYPE_BYTE_GRAY,BufferedImage.TYPE_INT_RGB}){
            byte[] jpeg=jpeg(type);int n=type==BufferedImage.TYPE_BYTE_GRAY?1:3;var ref=ImageIO.read(new ByteArrayInputStream(jpeg));
            String ps="<"+HexFormat.of().formatHex(jpeg)+"> /DCTDecode filter "+(12*7*n)+" string readstring pop";
            byte[] actual=interpreter(1000).executeStreaming(ps).getFirst().toString().getBytes(StandardCharsets.ISO_8859_1);int pos=0;
            for(int y=0;y<7;y++)for(int x=0;x<12;x++)if(n==1)assertEquals(ref.getRaster().getSample(x,y,0),actual[pos++]&255);else{
                int rgb=ref.getRGB(x,y);assertEquals(rgb>>>16&255,actual[pos++]&255);assertEquals(rgb>>>8&255,actual[pos++]&255);assertEquals(rgb&255,actual[pos++]&255);
            }
        }
    }
    @Test void portableBaselineGrayscaleAndRgb() throws Exception {
        var decoder=new PortableJpegDecoder();
        for(int type:new int[]{BufferedImage.TYPE_BYTE_GRAY,BufferedImage.TYPE_INT_RGB}){
            byte[] data=jpeg(type);int n=type==BufferedImage.TYPE_BYTE_GRAY?1:3;
            byte[] actual=decoder.decode(data,12,7,n,-1),reference=new Java2DDctDecoder().decode(data,12,7,n,-1);
            int error=0,max=0;
            for(int j=0;j<actual.length;j++){int d=Math.abs((actual[j]&255)-(reference[j]&255));error+=d;max=Math.max(max,d);}
            assertTrue(error/(double)actual.length<=2,"JPEG sample MAE "+error/(double)actual.length);
            assertTrue(max<=8,"JPEG max sample error "+max);
            assertThrows(IllegalArgumentException.class,()->decoder.decode(Arrays.copyOf(data,data.length-2),12,7,n,-1));
        }
    }
    @Test void portableProgressiveGrayscaleAndRgb() throws Exception {
        for(int type:new int[]{BufferedImage.TYPE_BYTE_GRAY,BufferedImage.TYPE_INT_RGB}){
            var image=new BufferedImage(37,29,type);
            for(int y=0;y<29;y++)for(int x=0;x<37;x++)image.setRGB(x,y,0xff000000|((x*7+y*5&255)<<16)|((y*9+x*3&255)<<8)|(x*y&255));
            byte[] data;
            var writer=ImageIO.getImageWritersByFormatName("JPEG").next();
            try(var buffer=new ByteArrayOutputStream();var output=ImageIO.createImageOutputStream(buffer)){
                writer.setOutput(output);var parameters=writer.getDefaultWriteParam();
                parameters.setProgressiveMode(javax.imageio.ImageWriteParam.MODE_DEFAULT);
                writer.write(null,new javax.imageio.IIOImage(image,null,null),parameters);output.flush();data=buffer.toByteArray();
            }finally{writer.dispose();}
            int n=type==BufferedImage.TYPE_BYTE_GRAY?1:3;
            byte[] actual=new PortableJpegDecoder().decode(data,37,29,n,-1),reference=new Java2DDctDecoder().decode(data,37,29,n,-1);
            int error=0,max=0;
            for(int j=0;j<actual.length;j++){int d=Math.abs((actual[j]&255)-(reference[j]&255));error+=d;max=Math.max(max,d);}
            assertTrue(error/(double)actual.length<=2,"Progressive JPEG sample MAE "+error/(double)actual.length);
            assertTrue(max<=8,"Progressive JPEG max sample error "+max);
            assertThrows(IllegalArgumentException.class,()->new PortableJpegDecoder().decode(Arrays.copyOf(data,data.length-2),37,29,n,-1));
        }
    }
    @Test void progressiveRestartAndCmyk() throws Exception {
        for(String name:new String[]{"progressive-restart","progressive-cmyk","progressive-ycck"}){
            byte[] data;
            try(var source=getClass().getResourceAsStream("/portable-jpeg/"+name+".jpg")){assertNotNull(source);data=source.readAllBytes();}
            int n=name.endsWith("cmyk")||name.endsWith("ycck")?4:3;
            byte[] actual=new PortableJpegDecoder().decode(data,37,29,n,-1),reference=new Java2DDctDecoder().decode(data,37,29,n,-1);
            int error=0,max=0;
            for(int j=0;j<actual.length;j++){int d=Math.abs((actual[j]&255)-(reference[j]&255));error+=d;max=Math.max(max,d);}
            assertTrue(error/(double)actual.length<=2,name+" sample MAE "+error/(double)actual.length);
            assertTrue(max<=8,name+" max sample error "+max);
        }
    }
    @Test void exactEoiAndImageIntegration() throws Exception {
        byte[] image=jpeg(BufferedImage.TYPE_INT_RGB);
        var out=new ByteArrayOutputStream();out.write("12 7 8 [12 0 0 -7 0 7] currentfile /DCTDecode filter false 3 colorimage\n".getBytes(StandardCharsets.US_ASCII));out.write(image);out.write("\nshowpage".getBytes(StandardCharsets.US_ASCII));
        var page=interpreter(1000).renderStreaming(new ByteArrayInputStream(out.toByteArray()));
        assertEquals(252,page.drawings().getFirst().raster().samples().length);
    }
    @Test void truncatedAndLimitAndNoProvider() throws Exception {
        byte[] bytes=jpeg(BufferedImage.TYPE_INT_RGB);
        String ps="<"+HexFormat.of().formatHex(bytes)+"> /DCTDecode filter read";
        assertThrows(IllegalArgumentException.class,()->interpreter(20).executeStreaming(ps));
        assertThrows(IllegalArgumentException.class,()->new Interpreter(10000).executeStreaming(ps));
        String truncated="<"+HexFormat.of().formatHex(Arrays.copyOf(bytes,bytes.length-2))+"> /DCTDecode filter read";
        assertThrows(IllegalArgumentException.class,()->interpreter(1000).executeStreaming(truncated));
    }
}
