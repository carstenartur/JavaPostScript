package io.github.carstenartur.postscript.render;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import io.github.carstenartur.postscript.GraphicsModel.Drawing;

// PNG 2nd edition §§5, 10 and 11 define framing, filtering and the image chunks.
/** AWT-independent PNG encoder for embedded SVG raster operations. */
final class RasterPng {
    private RasterPng(){}
    static byte[] encode(Drawing drawing){
        var raster=drawing.raster();
        try{
            var bytes=new ByteArrayOutputStream();
            var out=new DataOutputStream(bytes);
            header(out,raster.width(),raster.height());
            var compressed=new ByteArrayOutputStream();
            try(var z=new DeflaterOutputStream(compressed)){
                var c=drawing.color();
                int maskRgb=((int)Math.round(c.red()*255)<<16)
                        |((int)Math.round(c.green()*255)<<8)|(int)Math.round(c.blue()*255);
                boolean mask=raster.format()==io.github.carstenartur.postscript.RasterImage.Format.MASK8;
                int capacity=Math.min(2048,raster.width());
                byte[] block=new byte[1+4*capacity];
                for(int y=0;y<raster.height();y++){
                    for(int x=0;x<raster.width();){
                        int end=x+Math.min(capacity,raster.width()-x);
                        int at=0;
                        if(x==0)block[at++]=0; // One filter byte per scanline.
                        for(;x<end;x++){
                            int rgb=mask?maskRgb:raster.rgb(x,y);
                            block[at++]=(byte)(rgb>>>16);
                            block[at++]=(byte)(rgb>>>8);
                            block[at++]=(byte)rgb;
                            block[at++]=(byte)switch(raster.format()){
                                case MASK8 -> raster.sample(x,y,0);
                                case RGBA8 -> raster.sample(x,y,3);
                                default -> 255;
                            };
                        }
                        z.write(block,0,at);
                    }
                }
            }
            chunk(out,"IDAT",compressed.toByteArray());
            chunk(out,"IEND",new byte[0]);
            return bytes.toByteArray();
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    static void header(DataOutputStream out,int width,int height)throws IOException{
        header(out,width,height,6);
    }
    static void header(DataOutputStream out,int width,int height,int colorType)throws IOException{
        out.writeLong(0x89504e470d0a1a0aL);
        var header=new ByteArrayOutputStream();
        var h=new DataOutputStream(header);
        h.writeInt(width);h.writeInt(height);
        h.write(new byte[]{8,(byte)colorType,0,0,0});
        chunk(out,"IHDR",header.toByteArray());
    }
    static void chunk(DataOutputStream out,String name,byte[] data)throws IOException{
        chunk(out,name,data,data.length);
    }
    static void chunk(DataOutputStream out,String name,byte[] data,int length)throws IOException{
        byte[] type=name.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var crc=new CRC32();crc.update(type);crc.update(data,0,length);
        out.writeInt(length);out.write(type);out.write(data,0,length);out.writeInt((int)crc.getValue());
    }
}
