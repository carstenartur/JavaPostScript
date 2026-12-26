package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.DctDecoder;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Optional JDK JPEG provider. Grayscale returns samples, RGB returns color-transformed RGB unless raw is requested. */
public final class Java2DDctDecoder implements DctDecoder,io.github.carstenartur.postscript.FaxDecoder {
    @Override public byte[] group4(byte[] data,int width,int height,boolean blackIsOne){
        return Group4Strip.read(data,width,height,blackIsOne);
    }
    @Override public byte[] decode(byte[] jpeg,int width,int height,int components,int colorTransform){
        if(components!=1&&components!=3&&components!=4)throw new IllegalArgumentException("unsupported JPEG components");
        var readers=ImageIO.getImageReadersByFormatName("JPEG");
        if(!readers.hasNext())throw new IllegalArgumentException("ioerror: JPEG reader unavailable");
        var reader=readers.next();
        try(var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(jpeg))){
            reader.setInput(stream,true,false);
            if(reader.getWidth(0)!=width||reader.getHeight(0)!=height)throw new IllegalArgumentException("ioerror: JPEG dimensions changed");
            var out=new byte[Math.multiplyExact(Math.multiplyExact(width,height),components)];int pos=0;
            int adobe=adobeTransform(jpeg);
            if(components==4||components==1||colorTransform==0||colorTransform==1){
                var raster=reader.readRaster(0,null);
                if(raster.getNumBands()!=components)throw new IllegalArgumentException("ioerror: JPEG component mismatch");
                boolean ycck=components==4&&(adobe==2||adobe<0&&colorTransform==1);
                boolean convert=ycck||components==3&&colorTransform==1;
                // Inverting all eight bits maps the rounded channel to its ink complement.
                int mask=ycck?255:0;
                for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                    if(convert){
                        int luma=raster.getSample(x,y,0),cb=raster.getSample(x,y,1)-128,cr=raster.getSample(x,y,2)-128;
                        out[pos++]=(byte)(mask^sample(luma+1.402*cr));
                        out[pos++]=(byte)(mask^sample(luma-0.344136*cb-0.714136*cr));
                        out[pos++]=(byte)(mask^sample(luma+1.772*cb));
                        if(ycck)out[pos++]=(byte)raster.getSample(x,y,3);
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
    /** Adobe APP14 is authoritative for 4-component JPEGs; keep encoded ink polarity. */
    private static int adobeTransform(byte[] jpeg){
        int pos=2;
        while(pos+1<jpeg.length){
            if((jpeg[pos++]&255)!=255)break;
            int marker;do{if(pos>=jpeg.length)return -1;marker=jpeg[pos++]&255;}while(marker==255);
            if(marker==218||marker==217)return -1;
            if(marker==1)continue;
            if(pos+2>jpeg.length)return -1;
            int length=(jpeg[pos]&255)<<8|(jpeg[pos+1]&255);
            if(length<2||length>jpeg.length-pos)return -1;
            if(marker==238&&length>=14&&jpeg[pos+2]=='A'&&jpeg[pos+3]=='d'&&jpeg[pos+4]=='o'&&jpeg[pos+5]=='b'&&jpeg[pos+6]=='e')return jpeg[pos+13]&255;
            pos+=length;
        }
        return -1;
    }
    private static byte sample(double value){return (byte)Math.clamp(Math.round(value),0,255);}
}
