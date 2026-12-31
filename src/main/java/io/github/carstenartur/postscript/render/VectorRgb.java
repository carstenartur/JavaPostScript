package io.github.carstenartur.postscript.render;

import jdk.incubator.vector.ByteVector;
import jdk.incubator.vector.IntVector;
import jdk.incubator.vector.VectorShuffle;
import jdk.incubator.vector.VectorSpecies;
import static jdk.incubator.vector.VectorOperators.LSHR;

/** Only loaded when the launcher has resolved jdk.incubator.vector. */
final class VectorRgb {
    static final boolean AVAILABLE=true;
    private static final VectorSpecies<Integer> INTS=IntVector.SPECIES_PREFERRED;
    private static final VectorSpecies<Byte> BYTES=VectorSpecies.of(byte.class,INTS.vectorShape());
    // reinterpretAsBytes uses little-endian lanes. Compact B,G,R,A to R,G,B.
    private static final VectorShuffle<Byte> RGB=VectorShuffle.fromOp(BYTES,
            i->i>=3*INTS.length()?0:i/3*4+2-i%3);

    private static final VectorShuffle<Byte> SWAP_RB=VectorShuffle.fromOp(BYTES,
            i->(i&1)==0?i^2:i);
    private static final VectorShuffle<Byte> EXPAND=VectorShuffle.fromOp(BYTES,
            i->i%4==3?0:i/4*3+2-i%4);

    private VectorRgb(){}

    static int pack(int[] pixels,int count,byte[] rgba,int at){
        int end=INTS.loopBound(count);
        for(int i=0;i<end;i+=INTS.length())
            IntVector.fromArray(INTS,pixels,i).reinterpretAsBytes().rearrange(SWAP_RB).intoArray(rgba,at+4*i);
        return end;
    }

    // RGB loads overlap. Stop before a full register would cross the sample boundary.
    static void expand(java.nio.ByteBuffer samples,int components,int[] pixels){
        var bytes=java.lang.foreign.MemorySegment.ofBuffer(samples);
        boolean opaque=components==3;
        var shuffle=opaque?EXPAND:SWAP_RB;
        int alpha=opaque?0xff000000:0;
        int i=0,j=0;
        for(;j<=samples.limit()-BYTES.length();j+=components*INTS.length(),i+=INTS.length()){
            var v=ByteVector.fromMemorySegment(BYTES,bytes,j,java.nio.ByteOrder.LITTLE_ENDIAN);
            v.rearrange(shuffle).reinterpretAsInts().or(alpha).intoArray(pixels,i);
        }
        for(;j<samples.limit();j+=components){
            int a=opaque?alpha:samples.get(j+3)<<24;
            pixels[i++]=a|((samples.get(j)&255)<<16)|((samples.get(j+1)&255)<<8)|(samples.get(j+2)&255);
        }
    }

    static int convert(int[] pixels,int offset,byte[] row){
        int x=0;
        // The next store or the scalar tail overwrites the surplus lanes.
        // Never rely on padding after the last pixel of a row.
        for(;3*x<=row.length-BYTES.length();x+=INTS.length()){
            var argb=IntVector.fromArray(INTS,pixels,offset+x);
            var alpha=argb.lanewise(LSHR,24);
            if(alpha.eq(0).allTrue())argb=IntVector.broadcast(INTS,-1);
            else if(!alpha.eq(255).allTrue()){
                // Red and blue share one multiply in disjoint 16-bit fields.
                // The rounded product plus its correction is at most 65407,
                // so no carry can cross between channels.
                var white=IntVector.broadcast(INTS,255).sub(alpha);
                var rb=argb.and(0x00ff00ff).mul(alpha).add(0x00800080);
                rb=rb.add(rb.lanewise(LSHR,8).and(0x00ff00ff)).lanewise(LSHR,8).and(0x00ff00ff);
                var green=argb.lanewise(LSHR,8).and(255).mul(alpha).add(128);
                green=green.add(green.lanewise(LSHR,8)).and(0xff00);
                argb=rb.or(green).add(white.mul(0x010101));
            }
            argb.reinterpretAsBytes().rearrange(RGB).intoArray(row,x*3);
        }
        return x;
    }
}
