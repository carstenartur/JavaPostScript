package io.github.carstenartur.postscript;
import java.nio.charset.StandardCharsets;
final class PsString {
    private final byte[] bytes;
    PsString(int length){bytes=new byte[length];}
    int length(){return bytes.length;}
    int get(int index){return Byte.toUnsignedInt(bytes[index]);}
    void set(int index,int value){bytes[index]=(byte)value;}
    @Override public String toString(){return new String(bytes,StandardCharsets.ISO_8859_1);}
}
