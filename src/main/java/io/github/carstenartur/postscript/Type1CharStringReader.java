package io.github.carstenartur.postscript;

/** Reader for decrypted Type 1 charstrings (not Type 2/CFF). */
final class Type1CharStringReader {
    record Token(boolean number,int value) {}
    private static final Token[] SINGLE=singleTokens();
    private static Token[] singleTokens(){
        var result=new Token[247];
        for(int i=0;i<result.length;i++)result[i]=i>=32?new Token(true,i-139):new Token(false,i);
        return result;
    }
    private final byte[] bytes;
    private int position;
    Type1CharStringReader(byte[] bytes,int limit){
        if(limit<0||bytes.length>limit)throw new IllegalArgumentException("charstring limit");
        this.bytes=bytes.clone();
    }
    private int read(){
        if(position>=bytes.length)throw new IllegalArgumentException("truncated charstring");
        return Byte.toUnsignedInt(bytes[position++]);
    }
    Token next(){
        if(position==bytes.length)return null;
        int b=read();
        if(b>=32&&b<=246)return SINGLE[b];
        if(b>=247&&b<=250)return new Token(true,(b-247)*256+read()+108);
        if(b>=251&&b<=254)return new Token(true,-(b-251)*256-read()-108);
        if(b==255)return new Token(true,(read()<<24)|(read()<<16)|(read()<<8)|read());
        if(b==12)return new Token(false,0x0c00|read());
        return SINGLE[b];
    }
}
