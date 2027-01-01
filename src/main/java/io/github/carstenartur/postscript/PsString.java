package io.github.carstenartur.postscript;
import java.nio.charset.StandardCharsets;
/**
 * PLRM §3.3.7 and §8.2 (getinterval) define a string as mutable bytes with shared intervals. Each
 * view retains its own bounds.
 */
final class PsString {
    private final byte[] bytes;
    private final int offset,length;
    PsString(int length){bytes=new byte[length];offset=0;this.length=length;}
    private PsString(byte[] bytes,int offset,int length){this.bytes=bytes;this.offset=offset;this.length=length;}
    PsString alias(){return new PsString(bytes,offset,length);}
    PsString prefix(int count){return view(0,count);}
    PsString view(int start,int count){
        if(start<0||count<0||start>length||count>length-start)throw new IllegalArgumentException("rangecheck");
        return start==0&&count==length?this:new PsString(bytes,offset+start,count);
    }
    Object storageIdentity(){return bytes;}
    int storageOffset(){return offset;}
    int length(){return length;}
    void copyTo(int start,byte[] target,int destination,int count){
        java.util.Objects.checkFromIndexSize(start,count,length);
        System.arraycopy(bytes,offset+start,target,destination,count);
    }
    /** Independent read position within this interval, without a text copy. */
    java.util.function.IntSupplier reader(){
        return new java.util.function.IntSupplier(){
            private int position;
            @Override public int getAsInt(){return position<length?get(position++):-1;}
        };
    }
    int get(int index){return Byte.toUnsignedInt(bytes[offset+java.util.Objects.checkIndex(index,length)]);}
    void set(int index,int value){bytes[offset+java.util.Objects.checkIndex(index,length)]=(byte)value;}
    @Override public String toString(){return new String(bytes,offset,length,StandardCharsets.ISO_8859_1);}
}
