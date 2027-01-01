package io.github.carstenartur.postscript.render;

import java.io.IOException;
import io.github.carstenartur.document.desktop.CcittStrip;

// ITU-T T.6 §2 defines the Group 4 coding. Strip limits are local policy.
final class Group4Strip {
    private Group4Strip(){}
    static byte[] read(byte[] encoded,int width,int height,boolean blackIsOne){
        if(width<=0||height<=0||(long)width*height>8_000_000L||encoded.length==0||encoded.length>10_000_000)
            throw new IllegalArgumentException("limitcheck: Group 4 strip");
        try {
            var image=CcittStrip.read(encoded,width,height,8_000_000,true,4,0);
            int stride=(width+7)/8;
            var packed=new byte[stride*height];
            for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                boolean black=(image.getRGB(x,y)&255)==0;
                if(black==blackIsOne)packed[y*stride+x/8]|=(byte)(128>>(x%8));
            }
            return packed;
        }catch(IOException|IndexOutOfBoundsException ex){
            throw new IllegalArgumentException("ioerror: malformed fax",ex);
        }
    }
}
