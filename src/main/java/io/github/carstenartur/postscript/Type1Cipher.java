package io.github.carstenartur.postscript;

/**
 * Type 1 font cipher primitive, independent of input and interpreter state.
 *
 * Adobe Type 1 Font Format v1.1 §§7.1–7.3 specifies the distinct eexec and charstring contexts
 * used when reading Type 1 fonts.
 */
final class Type1Cipher {
    static final int EEXEC_SEED=55665;
    static final int CHARSTRING_SEED=4330;
    private int state;
    Type1Cipher(int seed){
        if(seed<0||seed>65535) throw new IllegalArgumentException("cipher seed");
        state=seed;
    }
    int decode(int encrypted){
        if(encrypted<0||encrypted>255) throw new IllegalArgumentException("cipher byte");
        int plain=encrypted^(state>>>8);
        state=((encrypted+state)*52845+22719)&65535;
        return plain;
    }
    static byte[] decrypt(byte[] encrypted,int seed,int discard,int limit){
        if(discard<0||discard>encrypted.length||limit<0||encrypted.length>limit)
            throw new IllegalArgumentException("cipher input limit");
        var cipher=new Type1Cipher(seed);
        byte[] result=new byte[encrypted.length-discard];
        for(int i=0;i<encrypted.length;i++){
            int value=cipher.decode(Byte.toUnsignedInt(encrypted[i]));
            if(i>=discard) result[i-discard]=(byte)value;
        }
        return result;
    }
}
