package io.github.carstenartur.postscript;

/** Type 1 eexec stream framing. Read only the prefix before choosing binary or ASCII hex. */
final class EexecInput {
    private final Lexer.Cursor source;
    private final Type1Cipher cipher=new Type1Cipher(Type1Cipher.EEXEC_SEED);
    private final Runnable charge;
    private final boolean binary;
    EexecInput(Lexer.Cursor source,Runnable charge){
        this.source=source;
        this.charge=charge;
        int prefix=0;
        boolean hex=true;
        for(int i=0;i<4;i++){
            int b=nextByte();
            while(i==0&&space(b))b=nextByte();
            if(b<0)throw new IllegalArgumentException("truncated eexec prefix");
            prefix=(prefix<<8)|b;
            if(digit(b)<0)hex=false;
        }
        binary=!hex;
        if(binary){
            for(int shift=24;shift>=0;shift-=8)cipher.decode((prefix>>>shift)&255);
        }else{
            for(int shift=24;shift>=8;shift-=16)
                cipher.decode((digit((prefix>>>shift)&255)<<4)|digit((prefix>>>(shift-8))&255));
            for(int i=0;i<2;i++)if(read()<0)throw new IllegalArgumentException("truncated eexec prefix");
        }
    }
    private int nextByte(){charge.run();return source.readByte();}
    private static boolean space(int b){return b==0||b==9||b==10||b==12||b==13||b==32;}
    private static int digit(int b){
        if(b>='0'&&b<='9')return b-'0';
        if(b>='a'&&b<='f')return b-'a'+10;
        if(b>='A'&&b<='F')return b-'A'+10;
        return -1;
    }
    private int nibble(){
        int b=nextByte();
        while(space(b))b=nextByte();
        if(b<0)return -1;
        int value=digit(b);
        if(value<0)throw new IllegalArgumentException("invalid eexec hex data");
        return value;
    }
    int read(){
        if(binary){
            int b=nextByte();
            return b<0?-1:cipher.decode(b);
        }
        int high=nibble();
        if(high<0)return -1;
        int low=nibble();
        if(low<0)throw new IllegalArgumentException("truncated eexec byte");
        return cipher.decode((high<<4)|low);
    }
}
