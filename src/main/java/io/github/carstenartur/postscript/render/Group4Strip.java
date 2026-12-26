package io.github.carstenartur.postscript.render;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Supply the JDK TIFF reader with one strip and fixed, validated metadata. */
final class Group4Strip {
    private Group4Strip(){}
    private static void tag(ByteBuffer b,int id,int type,int value){
        b.putShort((short)id).putShort((short)type).putInt(1).putInt(type==3?value<<16:value);
    }
    static byte[] read(byte[] encoded,int width,int height,boolean blackIsOne){
        if(width<=0||height<=0||(long)width*height>8_000_000L||encoded.length==0||encoded.length>10_000_000)
            throw new IllegalArgumentException("limitcheck: Group 4 strip");
        int header=8+2+9*12+4;
        var b=ByteBuffer.allocate(header+encoded.length);
        b.putInt(0x4d4d002a).putInt(8).putShort((short)9);
        tag(b,256,4,width);tag(b,257,4,height);tag(b,258,3,1);
        tag(b,259,3,4);tag(b,262,3,0);tag(b,273,4,header);
        tag(b,277,3,1);tag(b,278,4,height);tag(b,279,4,encoded.length);
        b.putInt(0).put(encoded);
        var readers=ImageIO.getImageReadersByFormatName("TIFF");
        if(!readers.hasNext())throw new IllegalArgumentException("ioerror: no TIFF reader");
        var reader=readers.next();
        try(var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(b.array()))){
            reader.setInput(stream,true,true);
            reader.addIIOReadWarningListener((source,warning)->{throw new IllegalArgumentException("ioerror: malformed fax");});
            var image=reader.read(0);
            int stride=(width+7)/8;
            var packed=new byte[stride*height];
            for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                boolean black=(image.getRGB(x,y)&255)==0;
                if(black==blackIsOne)packed[y*stride+x/8]|=(byte)(128>>(x%8));
            }
            return packed;
        }catch(IOException|IndexOutOfBoundsException ex){
            throw new IllegalArgumentException("ioerror: malformed fax",ex);
        }finally{reader.dispose();}
    }
}
