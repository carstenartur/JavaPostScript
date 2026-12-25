package io.github.carstenartur.postscript;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.IIOImage;
import org.openjdk.jmh.annotations.*;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class PngCompressionBenchmark {
    @Param({"default","0.0","0.5","0.75","0.9","1.0"})
    public String quality;
    @Param({"1280","1920","3840"})
    public int width;
    @Param({"gradient","noise","vector"})
    public String pattern;
    private BufferedImage image;
    @Setup public void setup() throws Exception {
        int height=width*9/16;
        image=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
        var random=new java.util.Random(42);
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            int rgb=switch(pattern){
                case "gradient" -> (x*255/(width-1)<<16)|(y*255/(height-1)<<8)|((x^y)&255);
                case "noise" -> random.nextInt(1<<24);
                case "vector" -> (x%128<3||y%128<3)?0x202020:((x/128+y/128)%2==0?0xffffff:0xe0e8ff);
                default -> throw new IllegalArgumentException(pattern);
            };
            image.setRGB(x,y,0xff000000|rgb);
        }
        byte[] encoded=encode();
        var decoded=ImageIO.read(new ByteArrayInputStream(encoded));
        for(int y=0;y<height;y++)for(int x=0;x<width;x++)
            if(image.getRGB(x,y)!=decoded.getRGB(x,y))throw new IllegalStateException("PNG pixel mismatch");
        System.out.printf("PNG size width=%d quality=%s pattern=%s bytes=%d%n",width,quality,pattern,encoded.length);
    }
    @Benchmark public byte[] encode() throws java.io.IOException {
        var bytes=new ByteArrayOutputStream();
        var writer=ImageIO.getImageWritersByFormatName("png").next();
        try(var output=new javax.imageio.stream.MemoryCacheImageOutputStream(bytes)){
            writer.setOutput(output);
            var param=writer.getDefaultWriteParam();
            if(!quality.equals("default")){
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(Float.parseFloat(quality));
            }
            writer.write(null,new IIOImage(image,null,null),param);
        }finally{writer.dispose();}
        return bytes.toByteArray();
    }
}
