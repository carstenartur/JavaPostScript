package io.github.carstenartur.postscript;

import java.util.Arrays;

/**
 * ISO Latin-1 encoding vector using PostScript glyph names.
 *
 * PLRM §5.3 and Appendix E.7 give the PostScript slots, including the glyph names that differ
 * from a direct Unicode mapping.
 */
final class Latin1Encoding {
    private Latin1Encoding(){}
    private static final Object[] TEMPLATE=template();
    static PsArray create(){return new PsArray(TEMPLATE.clone());}
    private static Object[] template(){
        Object[] values=StandardEncoding.create().toArray();
        values[45]=new Interpreter.Name("minus");
        Arrays.fill(values,128,256,new Interpreter.Name(".notdef"));
        fill(values,144,"dotlessi grave acute circumflex tilde macron breve dotaccent dieresis .notdef ring cedilla .notdef hungarumlaut ogonek caron");
        fill(values,160,"space exclamdown cent sterling currency yen brokenbar section dieresis copyright ordfeminine guillemotleft logicalnot hyphen registered macron degree plusminus twosuperior threesuperior acute mu paragraph periodcentered cedilla onesuperior ordmasculine guillemotright onequarter onehalf threequarters questiondown Agrave Aacute Acircumflex Atilde Adieresis Aring AE Ccedilla Egrave Eacute Ecircumflex Edieresis Igrave Iacute Icircumflex Idieresis Eth Ntilde Ograve Oacute Ocircumflex Otilde Odieresis multiply Oslash Ugrave Uacute Ucircumflex Udieresis Yacute Thorn germandbls agrave aacute acircumflex atilde adieresis aring ae ccedilla egrave eacute ecircumflex edieresis igrave iacute icircumflex idieresis eth ntilde ograve oacute ocircumflex otilde odieresis divide oslash ugrave uacute ucircumflex udieresis yacute thorn ydieresis");
        return values;
    }
    private static void fill(Object[] values,int start,String names){
        for(String name:names.split(" ")) values[start++]=new Interpreter.Name(name);
    }
}
