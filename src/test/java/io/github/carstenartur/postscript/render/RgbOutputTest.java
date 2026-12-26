package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.Matrix;
import io.github.carstenartur.postscript.RasterImage;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RgbOutputTest {
    @Test void allAlphaValuesAndVectorTails() throws Exception {
        checkRows();
        checkPacking();
    }

    @Test void optionalModuleAndExplicitFallback() throws Exception {
        String classes=Path.of(Java2DRenderer.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                +java.io.File.pathSeparator+Path.of(RgbOutputTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        for(boolean scalar:new boolean[]{false,true}){
            var process=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
                    "--add-modules","jdk.incubator.vector","-Dpostscript.scalarRgb="+scalar,"-Dpostscript.vectorPng=true",
                    "-cp",classes,RgbOutputTest.class.getName()).inheritIO().start();
            assertEquals(0,process.waitFor());
        }
    }

    public static void main(String[] args) throws Exception {
        if(Java2DRenderer.VECTOR_RGB==Boolean.getBoolean("postscript.scalarRgb"))throw new AssertionError("RGB mode");
        checkRows();
        checkPacking();
    }

    private static void checkPacking() throws Exception {
        var random=new Random(731);
        for(int count:new int[]{1,31,32,33,255,256,257,2047,2048,2049}){
            int[] pixels=random.ints(count).toArray();
            byte[] output=new byte[4*count+7];
            PngOutput.pack(pixels,count,output,3);
            var expected=java.nio.ByteBuffer.allocate(output.length);
            expected.position(3);
            for(int pixel:pixels)expected.putInt(Integer.rotateLeft(pixel,8));
            if(!java.util.Arrays.equals(expected.array(),output))throw new AssertionError("PNG "+count);
            for(var format:new RasterImage.Format[]{RasterImage.Format.RGB8,RasterImage.Format.RGBA8}){
                byte[] input=new byte[count*format.components()];
                random.nextBytes(input);
                var raster=new RasterImage(count,1,format,input,Matrix.identity(),count);
                var view=raster.sampleView();
                if(!view.isReadOnly()||view.hasArray())throw new AssertionError("mutable view");
                if(Java2DRenderer.VECTOR_RGB){
                    int[] reference=new int[count];
                    raster.copyArgb(reference,0);
                    VectorRgb.expand(view,format.components(),pixels);
                    if(!java.util.Arrays.equals(reference,pixels))throw new AssertionError(format+" "+count);
                }
            }
        }
        var image=new BufferedImage(2072,8,BufferedImage.TYPE_INT_ARGB);
        int[] data=((DataBufferInt)image.getRaster().getDataBuffer()).getData();
        java.util.Arrays.setAll(data,i->random.nextInt());
        var sub=image.getSubimage(7,2,2049,5);
        var path=java.nio.file.Files.createTempFile("rgba",".png");
        try{
            PngOutput.write(sub,path,PngOutput.Profile.FAST);
            var decoded=javax.imageio.ImageIO.read(path.toFile());
            for(int y=0;y<5;y++)for(int x=0;x<2049;x++)
                if(sub.getRGB(x,y)!=decoded.getRGB(x,y))throw new AssertionError("subimage");
        }finally{java.nio.file.Files.deleteIfExists(path);}
    }

    private static void checkRows() throws Exception {
        // Every possible channel/alpha pair, with different neighbour
        // channels to detect carry between the packed red and blue fields.
        var ramp=new BufferedImage(256,256,BufferedImage.TYPE_INT_ARGB);
        int[] pixels=((DataBufferInt)ramp.getRaster().getDataBuffer()).getData();
        for(int i=0;i<65536;i++){
            int v=i&255;
            pixels[i]=((i>>>8)<<24)|(v<<16)|((v^85)<<8)|(255-v);
        }
        // Rotate the rows so all values also occur outside scalar tails.
        for(int pass=0;pass<2;pass++){
            var bytes=new ByteArrayOutputStream();
            Java2DRenderer.writeRows(ramp,new byte[768],bytes);
            byte[] data=bytes.toByteArray();
            for(int i=0;i<pixels.length;i++){
                int a=pixels[i]>>>24;
                for(int c=0;c<3;c++){
                    int v=(pixels[i]>>>(16-8*c))&255;
                    if((data[3*i+c]&255)!=255-a+(v*a+127)/255)throw new AssertionError(i);
                }
            }
            for(int i=0;i<32768;i++){
                int j=i/128*256+i%128;
                int t=pixels[j];pixels[j]=pixels[j+128];pixels[j+128]=t;
            }
        }
        var random=new Random(217);
        for(int w=1;w<=263;w++){
            var image=new BufferedImage(w,5,BufferedImage.TYPE_INT_ARGB);
            int[] data=((DataBufferInt)image.getRaster().getDataBuffer()).getData();
            var expected=new ByteArrayOutputStream();
            for(int i=0;i<data.length;i++){
                int a=i<w?0:i<2*w?255:i&255;
                int p=a<<24|random.nextInt()&0xffffff;
                data[i]=p;
                for(int shift=16;shift>=0;shift-=8)
                    expected.write((a*((p>>>shift)&255)+(255-a)*255+127)/255);
            }
            var output=new ByteArrayOutputStream();
            Java2DRenderer.writeRows(image,new byte[3*w],output);
            if(!java.util.Arrays.equals(expected.toByteArray(),output.toByteArray()))throw new AssertionError("row width "+w);
        }
    }
}
