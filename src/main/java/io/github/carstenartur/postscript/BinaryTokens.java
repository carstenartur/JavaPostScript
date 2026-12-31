package io.github.carstenartur.postscript;

/** PLRM 3.14: byte order, bounded token framing and encoded name indices. */
final class BinaryTokens {
    private BinaryTokens(){}
    static int index(String name){return SystemNames.index(name);}
    static String name(int index){return SystemNames.name(index);}
    static IllegalArgumentException syntax(){return new IllegalArgumentException("syntaxerror: binary token");}
    static boolean binary(int ch){return ch>=128&&ch<=159;}
    static int intAt(String bytes,int at,int n,boolean little){
        if(at<0||n<1||n>4||at>bytes.length()-n)throw syntax();
        int result=0;
        for(int i=0;i<n;i++){int b=bytes.charAt(at+(little?n-1-i:i));if(b>255)throw syntax();result=(result<<8)|b;}
        return result;
    }
    static int width(int rep,boolean real){
        int kind=rep&127;
        if(kind<=31)return 4;
        if(kind<=47)return 2;
        if(real&&(kind==48||kind==49))return 4;
        throw syntax();
    }
    static double number(String bytes,int offset,int rep,boolean real){
        int n=width(rep,real),kind=rep&127,bits=intAt(bytes,offset,n,(rep&128)!=0);
        double value=kind>=48?Float.intBitsToFloat(bits):Math.scalb(n==2?(short)bits:bits,-(kind<32?kind:kind-32));
        if(!Double.isFinite(value))throw syntax();return value;
    }
}
