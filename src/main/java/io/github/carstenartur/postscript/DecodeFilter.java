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
    private Decoder decoder;
    private final Runnable charge;
    private int next=-2;
    private boolean closed,reading;
    private Runnable closeSource;
    void closeSourceWithFilter(Runnable action){closeSource=action;}
    record Options(int earlyChange,int predictor,int colors,int bits,int columns,int colorTransform,
                   int unitLength,boolean lowBitFirst){
        Options(int earlyChange,int predictor,int colors,int bits,int columns,int colorTransform){
            this(earlyChange,predictor,colors,bits,columns,colorTransform,8,false);
        }
        Options {
            if(unitLength<3||unitLength>8||unitLength!=8&&predictor!=1)
                throw new IllegalArgumentException("rangecheck: LZW unit length");
            if(earlyChange!=0&&earlyChange!=1||predictor!=1&&predictor!=2&&(predictor<10||predictor>15)||colors<=0||columns<=0||
               bits!=1&&bits!=2&&bits!=4&&bits!=8&&bits!=16||colorTransform< -1||colorTransform>1)throw new IllegalArgumentException("rangecheck: decode parameters");
        }
    }
    final String filterKind;
    DecodeFilter(String name,IntSupplier source,Runnable charge,Options options,DctDecoder dct,int maxInput,int maxSamples,int maxPixels){
        this.charge=charge;
        this.filterKind=name;
        IntSupplier input=()->{charge.run();return source.getAsInt();};
        long rowSamples=(long)options.colors()*options.columns();
        if(options.predictor()!=1&&(rowSamples>maxSamples||rowSamples*options.bits()>8L*maxSamples||rowSamples*options.bits()>Integer.MAX_VALUE))throw new IllegalArgumentException("limitcheck: predictor row");
        Decoder raw=switch(name){
            case "ASCIIHexDecode" -> new Hex(input);
            case "ASCII85Decode" -> Ascii85.filter(input);
            case "RunLengthDecode" -> new RunLength(input);
            case "FlateDecode" -> new Flate(input);
            case "LZWDecode" -> new Lzw(input,options);
            case "DCTDecode" -> new Dct(input,options.colorTransform(),dct,maxInput,maxSamples,maxPixels);
            default -> throw new IllegalArgumentException("undefined: "+name);
        };
        decoder=options.predictor()==1?raw:new Predictor(raw,options,charge);
    }
    DecodeFilter(IntSupplier source,Runnable charge,int count,String marker){
        filterKind="SubFileDecode";this.charge=charge;decoder=new SubFile(()->{charge.run();return source.getAsInt();},charge,count,marker);
    }
    private static final class Circular implements Decoder {
        final String data;
        int next;
        Circular(String data){this.data=data;}
        @Override public int read(){
            if(next==data.length())next=0;
            return data.charAt(next++);
        }
    }
    DecodeFilter(String data,Runnable charge){
        filterKind="ReusableStreamDecode";
        this.charge=charge;
        decoder=new Circular(data);
    }
    String originalThresholds(int size){
        return decoder instanceof Circular c&&c.data.length()==size?c.data:null;
    }
    private static final class SubFile implements Decoder {
        final IntSupplier input;final Runnable charge;final String marker;final int[] prefix;
        final java.util.ArrayDeque<Integer> ready=new java.util.ArrayDeque<>();
        int count,matched;boolean ended;
        SubFile(IntSupplier input,Runnable charge,int count,String marker){
            this.input=input;this.charge=charge;this.count=count;this.marker=marker;prefix=new int[marker.length()];
            for(int i=1,j=0;i<marker.length();i++){charge.run();while(j>0&&marker.charAt(i)!=marker.charAt(j)){charge.run();j=prefix[j-1];}if(marker.charAt(i)==marker.charAt(j))j++;prefix[i]=j;}
        }
        void flush(int n){for(int i=0;i<n;i++){charge.run();ready.add((int)marker.charAt(i)&255);}}
        @Override public int read(){
            if(marker.isEmpty()){if(ended)return -1;int b=input.getAsInt();if(count>0&&--count==0)ended=true;return b;}
            while(ready.isEmpty()&&!ended){
                int b=input.getAsInt();if(b<0){flush(matched);matched=0;ended=true;break;}
                while(matched>0&&b!=marker.charAt(matched)){charge.run();int keep=prefix[matched-1];flush(matched-keep);matched=keep;}
                if(b==marker.charAt(matched)){
                    if(++matched==marker.length()){
                        if(count==0)ended=true;else{flush(matched);if(--count==0)ended=true;}
                        matched=0;
                    }
                }else ready.add(b);
            }
            return ready.isEmpty()?-1:ready.removeFirst();
        }
    }
    // One decoded byte of lookahead consumes the end marker at exact image boundaries.
    int peekByte(){if(closed)return -1;if(next==-2)next=advance();return next;}
    boolean isOpen(){return !closed;}
    boolean isActive(){return reading;}
    int readByte(){
        if(closed)return -1;
        if(next==-2)next=advance();
        if(next<0)return -1;
        int value=next;next=advance();return value;
    }
    /** Copy only already decoded data. Keep one byte in lookahead so an
     * exact-length image consumes its end marker through the normal read path.
     * The image reader charges for every byte returned here. */
    int copyBuffered(byte[] target,int offset,int limit){
        if(limit<=0||next<0||closed)return 0;
        if(decoder instanceof RunLength run&&run.repeat&&run.remaining>0){
            int n=Math.min(limit,run.remaining);
            java.util.Arrays.fill(target,offset,offset+n,(byte)next);
            run.remaining-=n;
            return n;
        }
        if(decoder instanceof Flate flate&&flate.position<flate.length){
            int n=Math.min(limit,flate.length-flate.position);
            target[offset]=(byte)next;
            System.arraycopy(flate.output,flate.position,target,offset+1,n-1);
            flate.position+=n;
            next=flate.output[flate.position-1]&255;
            return n;
        }
        if(decoder instanceof Lzw lzw&&lzw.position>0){
            int n=Math.min(limit,lzw.position);
            for(int i=0;i<n;i++){
                target[offset+i]=(byte)next;
                next=lzw.output[--lzw.position]&255;
            }
            return n;
        }
        if(decoder instanceof Ascii85 ascii&&ascii.remaining>0){
            int n=Math.min(limit,ascii.remaining);
            for(int i=0;i<n;i++){
                target[offset+i]=(byte)next;
                next=ascii.emit();
            }
            return n;
        }
        return 0;
    }
    private int advance(){
        if(reading)throw new IllegalArgumentException("invalidaccess");
        charge.run();
        int value;
        reading=true;
        try{value=decoder.read();}finally{reading=false;}
        if(value<0)close();
        return value;
    }
    @Override public void close(){
        if(closed)return;
        if(reading)throw new IllegalArgumentException("invalidaccess");
        closed=true;
        // A VM checkpoint may keep the closed file itself alive for restore.
        var oldDecoder=decoder;
        decoder=null;
        var action=closeSource;
        closeSource=null;
        try{oldDecoder.close();}
        finally{if(action!=null)action.run();}
    }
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
        // A string literal requires ~> and reports syntaxerror (PLRM §8.2).
        // A filter can also reach the end of its source and reports ioerror.
        private final int literalStart;
        private Ascii85(IntSupplier input, int literalStart) {
            this.input = input;
            this.literalStart = literalStart;
        }
        static Ascii85 literal(IntSupplier input, int start) { return new Ascii85(input, start); }
        static Ascii85 filter(IntSupplier input) { return new Ascii85(input, -1); }
        private IllegalArgumentException badEncoding() {
            return literalStart < 0 ? malformed() : Lexer.syntax("invalid ASCII85 string", literalStart);
        }
        public int read(){
            if(remaining==0){
                if(ended)return -1;
                long value=0;int n=0;
                while(n<5){
                    int c=nonSpace(input);
                    if(c=='~'||literalStart<0&&c<0){
                        if((c=='~'&&input.getAsInt()!='>')||n==1)throw badEncoding();
                        ended=true;if(n==0)return -1;
                        remaining=n-1;
                        while(n++<5)value=value*85+84;
                        break;
                    }
                    if(c=='z'&&n==0){group=0;remaining=4;return emit();}
                    if(c<'!'||c>'u')throw badEncoding();
                    value=value*85+c-'!';n++;
                }
                if(value>0xffffffffL)throw badEncoding();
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
    private static final class Dct implements Decoder {
        private final IntSupplier source;
        private final int transform,maxInput,maxSamples,maxPixels;
        private final DctDecoder provider;
        private byte[] decoded;private int pos;
        Dct(IntSupplier source,int transform,DctDecoder provider,int maxInput,int maxSamples,int maxPixels){
            if(provider==null)throw new IllegalArgumentException("unsupported DCTDecode: no JPEG provider");
            this.source=source;this.transform=transform;this.provider=provider;this.maxInput=maxInput;this.maxSamples=maxSamples;this.maxPixels=maxPixels;
        }
        public int read(){
            if(decoded==null){
                var image=JpegFrame.read(source,maxInput,maxSamples,maxPixels);
                decoded=provider.decode(image.bytes(),image.width(),image.height(),image.components(),transform);
                if(decoded==null||decoded.length!=(long)image.width()*image.height()*image.components())throw malformed();
            }
            return pos<decoded.length?Byte.toUnsignedInt(decoded[pos++]):-1;
        }
        @Override public void close(){decoded=null;}
    }
    private static final class Predictor implements Decoder {
        private final Decoder raw;
        private final Runnable charge;
        private final Options options;
        private final int rowBytes,bytesPerPixel;
        private byte[] row,previous;
        private int pos;
        Predictor(Decoder raw,Options options,Runnable charge){
            this.raw=raw;this.options=options;this.charge=charge;
            rowBytes=(int)(((long)options.colors()*options.columns()*options.bits()+7)/8);
            bytesPerPixel=(int)(((long)options.colors()*options.bits()+7)/8);
            row=new byte[rowBytes];previous=new byte[rowBytes];pos=rowBytes;
        }
        public int read(){
            if(pos==rowBytes){
                charge.run();int first=raw.read();if(first<0)return -1;
                int filter=options.predictor()==2?-1:first;
                if(filter< -1||filter>4)throw malformed();
                int offset=0;
                if(filter==-1)row[offset++]=(byte)first;
                for(int i=offset;i<rowBytes;i++){charge.run();int b=raw.read();if(b<0)throw malformed();row[i]=(byte)b;}
                if(filter==-1)tiff();else png(filter);
                pos=0;
            }
            int b=Byte.toUnsignedInt(row[pos++]);
            if(pos==rowBytes&&options.predictor()!=2){var tmp=previous;previous=row;row=tmp;}
            return b;
        }
        private void tiff(){
            int bits=options.bits(),colors=options.colors(),samples=colors*options.columns(),mask=(1<<bits)-1;
            for(int i=colors;i<samples;i++){
                charge.run();int value=(sample(i*bits,bits)+sample((i-colors)*bits,bits))&mask;
                store(i*bits,bits,value);
            }
        }
        private int sample(int offset,int bits){
            int value=0;for(int i=0;i<bits;i++){int p=offset+i;value=(value<<1)|((row[p>>>3]>>>(7-(p&7)))&1);}return value;
        }
        private void store(int offset,int bits,int value){
            for(int i=0;i<bits;i++){int p=offset+i,m=1<<(7-(p&7));int b=row[p>>>3]&255;row[p>>>3]=(byte)((b&~m)|(((value>>>(bits-i-1))&1)*m));}
        }
        private void png(int filter){
            for(int i=0;i<rowBytes;i++){
                charge.run();int left=i<bytesPerPixel?0:row[i-bytesPerPixel]&255,up=previous[i]&255,diagonal=i<bytesPerPixel?0:previous[i-bytesPerPixel]&255;
                int predictor=switch(filter){case 0->0;case 1->left;case 2->up;case 3->(left+up)/2;case 4->paeth(left,up,diagonal);default->throw malformed();};
                row[i]=(byte)((row[i]&255)+predictor);
            }
        }
        private static int paeth(int a,int b,int c){int p=a+b-c,pa=Math.abs(p-a),pb=Math.abs(p-b),pc=Math.abs(p-c);return pa<=pb&&pa<=pc?a:pb<=pc?b:c;}
        @Override public void close(){raw.close();}
    }
    private static final class Lzw implements Decoder {
        private final IntSupplier input;
        private final int earlyChange,initialWidth,clear;
        private final boolean lowBitFirst;
        private final int[] prefix=new int[4096];
        private final byte[] suffix=new byte[4096],output=new byte[4096];
        private int width,nextCode,previous=-1,bits,bitBuffer,position;
        private boolean ended;
        // PLRM §3.13, Table 3.17. A unit expands to a byte even for small palettes.
        Lzw(IntSupplier input,Options options){
            this.input=input;
            earlyChange=options.earlyChange();
            lowBitFirst=options.lowBitFirst();
            initialWidth=options.unitLength()+1;
            clear=1<<options.unitLength();
            reset();
        }
        private void reset(){width=initialWidth;nextCode=clear+2;previous=-1;}
        private int code(){
            if(lowBitFirst){
                while(bits<width){bitBuffer|=required(input)<<bits;bits+=8;}
                int result=bitBuffer&((1<<width)-1);
                bitBuffer>>>=width;
                bits-=width;
                return result;
            }
            while(bits<width){bitBuffer=bitBuffer<<8|required(input);bits+=8;}
            bits-=width;return bitBuffer>>>bits&((1<<width)-1);
        }
        private int expand(int code){
            while(code>=clear+2){if(position>=output.length-1||code>=nextCode)throw malformed();output[position++]=suffix[code];code=prefix[code];}
            if(code<0||code>=clear||position>=output.length)throw malformed();
            output[position++]=(byte)code;return code;
        }
        public int read(){
            while(position==0){
                if(ended)return -1;
                int code=code();
                if(code==clear){reset();continue;}
                if(code==clear+1){ended=true;return -1;}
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
