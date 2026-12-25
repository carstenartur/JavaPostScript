package io.github.carstenartur.postscript;

import java.util.function.IntSupplier;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** Incremental, read-only decoding for in-memory and current-file PostScript sources. */
final class DecodeFilter implements AutoCloseable {
    private interface Decoder extends AutoCloseable {
        int read();
        @Override default void close() {}
    }
    private final Decoder decoder;
    private final Runnable charge;
    private int next=-2;
    private boolean closed;
    DecodeFilter(String name,IntSupplier source,Runnable charge,int earlyChange){
        this.charge=charge;
        IntSupplier input=()->{charge.run();return source.getAsInt();};
        decoder=switch(name){
            case "ASCIIHexDecode" -> new Hex(input);
            case "ASCII85Decode" -> new Ascii85(input);
            case "RunLengthDecode" -> new RunLength(input);
            case "FlateDecode" -> new Flate(input);
            case "LZWDecode" -> new Lzw(input,earlyChange);
            default -> throw new IllegalArgumentException("undefined: "+name);
        };
    }
    // One decoded byte of lookahead consumes the end marker at exact image boundaries.
    int readByte(){
        if(closed)return -1;
        if(next==-2)next=advance();
        if(next<0)return -1;
        int value=next;next=advance();return value;
    }
    private int advance(){
        charge.run();int value=decoder.read();
        if(value<0)close();
        return value;
    }
    @Override public void close(){if(!closed){closed=true;decoder.close();}}
    private static IllegalArgumentException malformed(){return new IllegalArgumentException("ioerror: malformed or truncated filter data");}
    private static boolean space(int c){return c==0||c==9||c==10||c==12||c==13||c==32;}
    private static int nonSpace(IntSupplier input){int c;do{c=input.getAsInt();}while(space(c));return c;}
    private static int required(IntSupplier input){int c=input.getAsInt();if(c<0)throw malformed();return c;}
    private static int digit(int c){
        if(c>='0'&&c<='9')return c-'0';
        if(c>='A'&&c<='F')return c-'A'+10;
        if(c>='a'&&c<='f')return c-'a'+10;
        throw malformed();
    }
    private static final class Hex implements Decoder {
        private final IntSupplier input;
        private boolean ended;
        Hex(IntSupplier input){this.input=input;}
        public int read(){
            if(ended)return -1;
            int high=nonSpace(input);if(high=='>'||high<0){ended=true;return -1;}
            int h=digit(high),low=nonSpace(input);
            if(low=='>'||low<0){ended=true;return h<<4;}
            return h<<4|digit(low);
        }
    }
    static final class Ascii85 implements Decoder {
        private final IntSupplier input;
        private long group;
        private int remaining;
        private boolean ended;
        Ascii85(IntSupplier input){this.input=input;}
        public int read(){
            if(remaining==0){
                if(ended)return -1;
                long value=0;int n=0;
                while(n<5){
                    int c=nonSpace(input);
                    if(c=='~'){
                        if(required(input)!='>'||n==1)throw malformed();
                        ended=true;if(n==0)return -1;
                        remaining=n-1;
                        while(n++<5)value=value*85+84;
                        break;
                    }
                    if(c=='z'&&n==0){group=0;remaining=4;return emit();}
                    if(c<'!'||c>'u')throw malformed();
                    value=value*85+c-'!';n++;
                }
                if(value>0xffffffffL)throw malformed();
                group=value;if(!ended)remaining=4;
            }
            return emit();
        }
        private int emit(){int value=(int)(group>>>24)&255;group=(group<<8)&0xffffffffL;remaining--;return value;}
    }
    private static final class RunLength implements Decoder {
        private final IntSupplier input;
        private int remaining,value;
        private boolean repeat,ended;
        RunLength(IntSupplier input){this.input=input;}
        public int read(){
            if(ended)return -1;
            if(remaining==0){
                int code=required(input);
                if(code==128){ended=true;return -1;}
                repeat=code>128;remaining=repeat?257-code:code+1;
                if(repeat)value=required(input);
            }
            remaining--;return repeat?value:required(input);
        }
    }
    private static final class Flate implements Decoder {
        private final IntSupplier input;
        private final Inflater inflater=new Inflater();
        private final byte[] compressed=new byte[1],output=new byte[8192];
        private int position,length;
        Flate(IntSupplier input){this.input=input;}
        public int read(){
            if(position<length)return Byte.toUnsignedInt(output[position++]);
            try{
                while(!inflater.finished()){
                    if(inflater.needsDictionary())throw malformed();
                    if(inflater.needsInput()){compressed[0]=(byte)required(input);inflater.setInput(compressed);}
                    length=inflater.inflate(output);position=0;
                    if(length>0)return Byte.toUnsignedInt(output[position++]);
                    if(!inflater.finished()&&!inflater.needsInput()&&!inflater.needsDictionary())throw malformed();
                }
                return -1;
            }catch(DataFormatException e){throw new IllegalArgumentException("ioerror: malformed Flate data",e);}
        }
        @Override public void close(){inflater.end();}
    }
    private static final class Lzw implements Decoder {
        private final IntSupplier input;
        private final int earlyChange;
        private final int[] prefix=new int[4096];
        private final byte[] suffix=new byte[4096],output=new byte[4096];
        private int width=9,nextCode=258,previous=-1,bits,bitBuffer,position;
        private boolean ended;
        Lzw(IntSupplier input,int earlyChange){this.input=input;this.earlyChange=earlyChange;}
        private int code(){
            while(bits<width){bitBuffer=bitBuffer<<8|required(input);bits+=8;}
            bits-=width;return bitBuffer>>>bits&((1<<width)-1);
        }
        private int expand(int code){
            while(code>=258){if(position>=output.length-1||code>=nextCode)throw malformed();output[position++]=suffix[code];code=prefix[code];}
            if(code<0||code>255||position>=output.length)throw malformed();
            output[position++]=(byte)code;return code;
        }
        public int read(){
            while(position==0){
                if(ended)return -1;
                int code=code();
                if(code==256){width=9;nextCode=258;previous=-1;continue;}
                if(code==257){ended=true;return -1;}
                int first;
                if(code==nextCode&&previous>=0&&nextCode<4096){
                    position=1;first=expand(previous);output[0]=(byte)first;
                }else{if(code>=nextCode)throw malformed();first=expand(code);}
                if(previous>=0&&nextCode<4096){
                    prefix[nextCode]=previous;suffix[nextCode]=(byte)first;nextCode++;
                    if(width<12&&nextCode+earlyChange==(1<<width))width++;
                }
                previous=code;
            }
            return Byte.toUnsignedInt(output[--position]);
        }
    }
}
