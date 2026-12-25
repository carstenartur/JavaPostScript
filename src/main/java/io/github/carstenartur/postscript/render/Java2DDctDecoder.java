package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.DctDecoder;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Optional JDK JPEG provider. Grayscale returns samples, RGB returns color-transformed RGB unless raw is requested. */
public final class Java2DDctDecoder implements DctDecoder {
    @Override public byte[] decode(byte[] jpeg,int width,int height,int components,int colorTransform){
        if(components!=1&&components!=3)throw new IllegalArgumentException("unsupported JPEG components");
        var readers=ImageIO.getImageReadersByFormatName("JPEG");
        if(!readers.hasNext())throw new IllegalArgumentException("ioerror: JPEG reader unavailable");
        var reader=readers.next();
        try(var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(jpeg))){
            reader.setInput(stream,true,false);
            if(reader.getWidth(0)!=width||reader.getHeight(0)!=height)throw new IllegalArgumentException("ioerror: JPEG dimensions changed");
            var out=new byte[Math.multiplyExact(Math.multiplyExact(width,height),components)];int pos=0;
            if(components==1||colorTransform==0||colorTransform==1){
                var raster=reader.readRaster(0,null);
                if(raster.getNumBands()!=components)throw new IllegalArgumentException("ioerror: JPEG component mismatch");
                for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                    if(components==3&&colorTransform==1){
                        int luma=raster.getSample(x,y,0),cb=raster.getSample(x,y,1)-128,cr=raster.getSample(x,y,2)-128;
                        out[pos++]=sample(luma+1.402*cr);out[pos++]=sample(luma-0.344136*cb-0.714136*cr);out[pos++]=sample(luma+1.772*cb);
                    }else for(int c=0;c<components;c++)out[pos++]=(byte)raster.getSample(x,y,c);
                }
            }else{
                var image=reader.read(0);
                for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                    int rgb=image.getRGB(x,y);out[pos++]=(byte)(rgb>>>16);out[pos++]=(byte)(rgb>>>8);out[pos++]=(byte)rgb;
                }
            }
            return out;
        }catch(IOException e){throw new IllegalArgumentException("ioerror: JPEG decode",e);}
        finally{reader.dispose();}
    }
    private static byte sample(double value){return (byte)Math.clamp(Math.round(value),0,255);}
}
