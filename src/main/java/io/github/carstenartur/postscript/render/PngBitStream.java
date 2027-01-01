package io.github.carstenartur.postscript.render;

import java.io.DataOutputStream;
import java.io.IOException;

// RFC 1951 §3.1.1 specifies bit order. RFC 1950 §2.2 specifies the Adler-32 trailer.
/** Little-endian DEFLATE bits in bounded IDAT chunks, followed by the
 * byte-aligned big-endian zlib checksum. Encoders supply at most 16 bits. */
abstract sealed class PngBitStream permits RunPng,SparsePng {
    private final DataOutputStream out;
    private final byte[] buffer=new byte[32768];
    private int used,bits,pending;

    PngBitStream(DataOutputStream out){this.out=out;}

    final void emit(int value,int width)throws IOException{
        pending|=value<<bits;
        bits+=width;
        while(bits>=8){
            buffer[used++]=(byte)pending;
            if(used==buffer.length){
                RasterPng.chunk(out,"IDAT",buffer);
                used=0;
            }
            pending>>>=8;
            bits-=8;
        }
    }

    final void trailer(int adler)throws IOException{
        if(bits>0)emit(0,8-bits);
        for(int shift=24;shift>=0;shift-=8)emit(adler>>>shift&255,8);
        if(used>0)RasterPng.chunk(out,"IDAT",buffer,used);
    }
}
