package io.github.carstenartur.postscript;

/** Incremental ASCII-hex eexec input. The caller owns stream termination. */
final class EexecInput {
    private final Lexer.Cursor source;
    private final Type1Cipher cipher=new Type1Cipher(Type1Cipher.EEXEC_SEED);
    private final Runnable charge;
    EexecInput(Lexer.Cursor source,Runnable charge){
        this.source=source;this.charge=charge;
        for(int i=0;i<4;i++) if(read()<0) throw new IllegalArgumentException("truncated eexec prefix");
    }
    private int nibble(){
        for(;;){
            charge.run();
            int b=source.readByte();
            if(b<0) return -1;
            if(b==0||b==9||b==10||b==12||b==13||b==32) continue;
            if(b>='0'&&b<='9') return b-'0';
            if(b>='a'&&b<='f') return b-'a'+10;
            if(b>='A'&&b<='F') return b-'A'+10;
            throw new IllegalArgumentException("invalid eexec hex data");
        }
    }
    int read(){
        int high=nibble();
        if(high<0) return -1;
        int low=nibble();
        if(low<0) throw new IllegalArgumentException("truncated eexec byte");
        return cipher.decode((high<<4)|low);
    }
}
