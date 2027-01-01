package io.github.carstenartur.postscript;

import java.util.function.IntSupplier;

/**
 * One component stream. Rows begin on byte boundaries, even for packed 12-bit samples.
 *
 * PLRM §4.10.2 and Table 4.20 specify high-order sample bits first and the effect of
 * MultipleDataSources on the number of input streams.
 */
final class ImageSamples {
    static final class EndOfData extends RuntimeException {
        private static final long serialVersionUID=1L;
    }

    private final IntSupplier source;
    private final int bits;
    private final int mask;
    private int buffer;
    private int available;

    static boolean identity(double[] decode){
        if(decode!=null)for(int i=0;i<decode.length;i+=2)
            if(decode[i]!=0||decode[i+1]!=1)return false;
        return true;
    }

    /** Apply an 8-bit Decode array after copying the packed input once. */
    static void remap(byte[] samples,double[] decode,int components){
        for(int channel=0;channel<components;channel++){
            double low=decode[2*channel],high=decode[2*channel+1];
            if(low==0&&high==1)continue;
            for(int i=channel;i<samples.length;i+=components){
                double fraction=(samples[i]&255)/255d;
                samples[i]=(byte)Math.round(Math.clamp((1-fraction)*low+fraction*high,0,1)*255);
            }
        }
    }

    static void validate(int bits){
        if(bits!=1&&bits!=2&&bits!=4&&bits!=8&&bits!=12&&bits!=16)
            throw new IllegalArgumentException("rangecheck: image sample depth");
    }

    ImageSamples(IntSupplier source,int bits){
        validate(bits);
        this.source=source;
        this.bits=bits;
        mask=(1<<bits)-1;
    }

    void beginRow(){available=0;}

    // When a 12-bit component crosses a procedure buffer boundary, fetch
    // the first byte of every plane before requesting a second one.
    void prefetch(){
        if(available==0){
            buffer=source.getAsInt();
            available=8;
        }
    }

    int next(){
        if(bits==8)return source.getAsInt();
        if(bits==16)return (source.getAsInt()<<8)|source.getAsInt();
        while(available<bits){
            buffer=(buffer<<8)|source.getAsInt();
            available+=8;
        }
        available-=bits;
        return (buffer>>>available)&mask;
    }
}
