package io.github.carstenartur.postscript;

/** PLRM 3.14: byte order, bounded token framing and encoded name indices. */
final class BinaryTokens {
    private BinaryTokens(){}
    // Standardized name indices (PLRM 3.14.3), cross-checked against Ghostscript 10.05.1.
    private static final String[] NAMES=("""
        abs add aload anchorsearch and arc arcn arct arcto array ashow astore
        awidthshow begin bind bitshift ceiling charpath clear cleartomark clip clippath closepath concat
        concatmatrix copy count counttomark currentcmykcolor currentdash currentdict currentfile currentfont currentgray currentgstate currenthsbcolor
        currentlinecap currentlinejoin currentlinewidth currentmatrix currentpoint currentrgbcolor currentshared curveto cvi cvlit cvn cvr
        cvrs cvs cvx def defineusername dict div dtransform dup end eoclip eofill
        eoviewclip eq exch exec exit file fill findfont flattenpath floor flush flushfile
        for forall ge get getinterval grestore gsave gstate gt identmatrix idiv idtransform
        if ifelse image imagemask index ineofill infill initviewclip inueofill inufill invertmatrix itransform
        known le length lineto load loop lt makefont matrix maxlength mod moveto
        mul ne neg newpath not null or pathbbox pathforall pop print printobject
        put putinterval rcurveto read readhexstring readline readstring rectclip rectfill rectstroke rectviewclip repeat
        restore rlineto rmoveto roll rotate round save scale scalefont search selectfont setbbox
        setcachedevice setcachedevice2 setcharwidth setcmykcolor setdash setfont setgray setgstate sethsbcolor setlinecap setlinejoin setlinewidth
        setmatrix setrgbcolor setshared shareddict show showpage stop stopped store string stringwidth stroke
        strokepath sub systemdict token transform translate truncate type uappend ucache ueofill ufill
        undef upath userdict ustroke viewclip viewclippath where widthshow write writehexstring writeobject writestring
        wtranslation xor xshow xyshow yshow FontDirectory SharedFontDirectory Courier Courier-Bold Courier-BoldOblique Courier-Oblique Helvetica
        Helvetica-Bold Helvetica-BoldOblique Helvetica-Oblique Symbol Times-Bold Times-BoldItalic Times-Italic Times-Roman execuserobject currentcolor currentcolorspace currentglobal
        execform filter findresource globaldict makepattern setcolor setcolorspace setglobal setpagedevice setpattern
        """).strip().split("\\s+");
    private static final java.util.Map<String,Integer> INDICES=new java.util.HashMap<>();
    static {for(int i=0;i<NAMES.length;i++)INDICES.put(NAMES[i],i);}
    static int index(String name){return INDICES.getOrDefault(name,-1);}
    static String name(int index){
        if(index<0||index>=NAMES.length)throw syntax();
        return NAMES[index];
    }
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
