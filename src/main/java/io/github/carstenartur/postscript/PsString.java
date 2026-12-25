package io.github.carstenartur.postscript;
import java.nio.charset.StandardCharsets;
final class PsString {
    private final byte[] bytes;
    private final int length;
    PsString(int length){bytes=new byte[length];this.length=length;}
    private PsString(byte[] bytes,int length){this.bytes=bytes;this.length=length;}
    PsString prefix(int count){if(count<0||count>length) throw new IllegalArgumentException("rangecheck");return count==length?this:new PsString(bytes,count); }
    int length(){return length;}
    void copyTo(int offset,byte[] target,int start,int count){
        java.util.Objects.checkFromIndexSize(offset,count,length);
        System.arraycopy(bytes,offset,target,start,count);
    }
    int get(int index){return Byte.toUnsignedInt(bytes[java.util.Objects.checkIndex(index,length)]);}
    void set(int index,int value){bytes[java.util.Objects.checkIndex(index,length)]=(byte)value;}
    @Override public String toString(){return new String(bytes,0,length,StandardCharsets.ISO_8859_1);}
}
