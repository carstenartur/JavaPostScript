package io.github.carstenartur.postscript.render;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import io.github.carstenartur.postscript.GraphicsModel.Drawing;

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
                for(int y=0;y<raster.height();y++){
                    z.write(0);
                    for(int x=0;x<raster.width();x++){
                        int first=raster.sample(x,y,0);
                        switch(raster.format()){
                            case GRAY8 -> {z.write(first);z.write(first);z.write(first);z.write(255);}
                            case RGBA8 -> {z.write(first);z.write(raster.sample(x,y,1));z.write(raster.sample(x,y,2));z.write(raster.sample(x,y,3));}
                            case RGB8 -> {z.write(first);z.write(raster.sample(x,y,1));z.write(raster.sample(x,y,2));z.write(255);}
                            case CMYK8 -> {int rgb=raster.rgb(x,y);z.write(rgb>>>16);z.write(rgb>>>8);z.write(rgb);z.write(255);}
                            case MASK8 -> {z.write((int)Math.round(c.red()*255));z.write((int)Math.round(c.green()*255));z.write((int)Math.round(c.blue()*255));z.write(first);}
                        }
                    }
                }
            }
            chunk(out,"IDAT",compressed.toByteArray());
            chunk(out,"IEND",new byte[0]);
            return bytes.toByteArray();
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    static void header(DataOutputStream out,int width,int height)throws IOException{
        out.writeLong(0x89504e470d0a1a0aL);
        var header=new ByteArrayOutputStream();
        var h=new DataOutputStream(header);
        h.writeInt(width);h.writeInt(height);
        h.write(new byte[]{8,6,0,0,0});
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
