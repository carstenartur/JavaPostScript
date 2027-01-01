package io.github.carstenartur.postscript;

import java.io.ByteArrayOutputStream;
import java.util.function.IntSupplier;

/**
 * Reads exactly one bounded JPEG through EOI, including progressive scans and stuffed marker
 * bytes.
 *
 * ITU-T T.81, Annex B specifies segment lengths, markers and entropy-coded data. PLRM §3.13.2
 * requires the filter to respect the boundary in the enclosing input stream.
 */
final class JpegFrame {
    record Image(byte[] bytes,int width,int height,int components) {}
    private final IntSupplier input;
    private final int limit,maxSamples,maxPixels;
    private final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    private int width,height,components;
    private JpegFrame(IntSupplier input,int limit,int maxSamples,int maxPixels){this.input=input;this.limit=limit;this.maxSamples=maxSamples;this.maxPixels=maxPixels;}
    static Image read(IntSupplier input,int limit,int maxSamples,int maxPixels){return new JpegFrame(input,limit,maxSamples,maxPixels).read();}
    private static IllegalArgumentException malformed(){return new IllegalArgumentException("ioerror: malformed or truncated JPEG");}
    private int byteValue(){
        if(bytes.size()>=limit)throw new IllegalArgumentException("limitcheck: JPEG input");
        int b=input.getAsInt();if(b<0||b>255)throw malformed();bytes.write(b);return b;
    }
    private int word(){return byteValue()<<8|byteValue();}
    private int marker(boolean entropy){
        while(true){
            int b=byteValue();
            if(b!=255){if(entropy)continue;throw malformed();}
            do{b=byteValue();}while(b==255);
            if(entropy&&(b==0||b>=208&&b<=215))continue;
            if(b==0)throw malformed();
            return b;
        }
    }
    private Image read(){
        if(word()!=0xffd8)throw malformed();boolean entropy=false,sawScan=false;
        for(;;){
            int marker=marker(entropy);entropy=false;
            if(marker==217){if(!sawScan||width==0)throw malformed();return new Image(bytes.toByteArray(),width,height,components);}
            if(marker==216||marker>=208&&marker<=215)throw malformed();
            if(marker==1)continue;
            int length=word()-2;if(length<0)throw malformed();
            if(marker>=192&&marker<=207&&marker!=196&&marker!=200&&marker!=204){
                if(marker!=192&&marker!=193&&marker!=194)throw new IllegalArgumentException("unsupported JPEG frame type");
                if(width!=0||length<6)throw malformed();
                int precision=byteValue();height=word();width=word();components=byteValue();length-=6;
                if(precision!=8||components<1||components>4||components==2&&marker!=192)
                    throw new IllegalArgumentException("unsupported JPEG precision or components");
                long pixels=(long)width*height;
                if(width==0||height==0||pixels>maxPixels||pixels>maxSamples/components)throw new IllegalArgumentException("limitcheck: JPEG dimensions");
                if(length!=3*components)throw malformed();
            }
            for(int i=0;i<length;i++)byteValue();
            if(marker==218){if(width==0)throw malformed();sawScan=true;entropy=true;}
        }
    }
}
