package io.github.carstenartur.postscript;

import java.util.HashMap;
import java.util.Map;

/** Sparse system name space for binary input (PLRM §3.14.3 and Appendix F).
 * A spelling may be indexed even if the corresponding operator is unavailable.
 */
final class SystemNames {
    private SystemNames(){}

    static final class Unassigned extends IllegalArgumentException {
        private static final long serialVersionUID=1L;
        private final int index;
        Unassigned(int index){
            super("undefined: system"+index);
            this.index=index;
        }
        Interpreter.Command command(){return Interpreter.Command.of("system"+index);}
    }

    private static final String[] SHORT=("""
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

    private static final int EXTENDED_BASE=256;
    private static final String[] EXTENDED=("""
        = == ISOLatin1Encoding StandardEncoding [ ] atan banddevice
        bytesavailable cachestatus closefile colorimage condition copypage cos countdictstack
        countexecstack cshow currentblackgeneration currentcacheparams currentcolorscreen currentcolortransfer currentcontext currentflat
        currenthalftone currenthalftonephase currentmiterlimit currentobjectformat currentpacking currentscreen currentstrokeadjust currenttransfer
        currentundercolorremoval defaultmatrix definefont deletefile detach deviceinfo dictstack echo
        erasepage errordict execstack executeonly exp false filenameforall fileposition
        fork framedevice grestoreall handleerror initclip initgraphics initmatrix instroke
        inustroke join kshow ln lock log mark monitor
        noaccess notify nulldevice packedarray quit rand rcheck readonly
        realtime renamefile renderbands resetfile reversepath rootfont rrand run
        scheck setblackgeneration setcachelimit setcacheparams setcolorscreen setcolortransfer setfileposition setflat
        sethalftone sethalftonephase setmiterlimit setobjectformat setpacking setscreen setstrokeadjust settransfer
        setucacheparams setundercolorremoval sin sqrt srand stack status statusdict
        true ucachestatus undefinefont usertime ustrokepath version vmreclaim vmstatus
        wait wcheck xcheck yield defineuserobject undefineuserobject UserObjects cleardictstack
        A B C D E F G H I J K L M N O P Q R S T U V W X Y Z
        a b c d e f g h i j k l m n o p q r s t u v w x y z
        setvmthreshold << >> currentcolorrendering currentdevparams currentoverprint currentpagedevice currentsystemparams
        currentuserparams defineresource findencoding gcheck glyphshow languagelevel product pstack
        resourceforall resourcestatus revision serialnumber setcolorrendering setdevparams setoverprint setsystemparams
        setuserparams startjob undefineresource GlobalFontDirectory ASCII85Decode ASCII85Encode ASCIIHexDecode ASCIIHexEncode
        CCITTFaxDecode CCITTFaxEncode DCTDecode DCTEncode LZWDecode LZWEncode NullEncode RunLengthDecode
        RunLengthEncode SubFileDecode CIEBasedA CIEBasedABC DeviceCMYK DeviceGray DeviceRGB Indexed
        Pattern Separation CIEBasedDEF CIEBasedDEFG DeviceN
        """).strip().split("\\s+");

    private static final Map<String,Integer> INDICES=new HashMap<>();
    static {
        for(int i=0;i<SHORT.length;i++)INDICES.put(SHORT[i],i);
        for(int i=0;i<EXTENDED.length;i++)INDICES.put(EXTENDED[i],i+EXTENDED_BASE);
    }

    static int index(String name){return INDICES.getOrDefault(name,-1);}

    static String name(int index){
        if(index>=0&&index<SHORT.length)return SHORT[index];
        if(index>=EXTENDED_BASE&&index-EXTENDED_BASE<EXTENDED.length)return EXTENDED[index-EXTENDED_BASE];
        if(index<0)throw BinaryTokens.syntax();
        throw new Unassigned(index);
    }
}
