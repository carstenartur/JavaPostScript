package io.github.carstenartur.postscript;

import java.util.Arrays;

/** ISO Latin-1 encoding vector using PostScript glyph names. */
final class Latin1Encoding {
    private Latin1Encoding(){}
    private static final Object[] TEMPLATE=template();
    static PsArray create(){return new PsArray(TEMPLATE.clone());}
    private static Object[] template(){
        Object[] values=new Object[256];
        Arrays.fill(values,new Interpreter.Name(".notdef"));
        fill(values,32,"space exclam quotedbl numbersign dollar percent ampersand quoteright parenleft parenright asterisk plus comma minus period slash zero one two three four five six seven eight nine colon semicolon less equal greater question at");
        for(int i=0;i<26;i++){
            values[65+i]=new Interpreter.Name(Character.toString((char)('A'+i)));
            values[97+i]=new Interpreter.Name(Character.toString((char)('a'+i)));
        }
        fill(values,91,"bracketleft backslash bracketright asciicircum underscore quoteleft");
        fill(values,123,"braceleft bar braceright asciitilde");
        fill(values,144,"dotlessi grave acute circumflex tilde macron breve dotaccent dieresis .notdef ring cedilla .notdef hungarumlaut ogonek caron");
        fill(values,160,"space exclamdown cent sterling currency yen brokenbar section dieresis copyright ordfeminine guillemotleft logicalnot hyphen registered macron degree plusminus twosuperior threesuperior acute mu paragraph periodcentered cedilla onesuperior ordmasculine guillemotright onequarter onehalf threequarters questiondown Agrave Aacute Acircumflex Atilde Adieresis Aring AE Ccedilla Egrave Eacute Ecircumflex Edieresis Igrave Iacute Icircumflex Idieresis Eth Ntilde Ograve Oacute Ocircumflex Otilde Odieresis multiply Oslash Ugrave Uacute Ucircumflex Udieresis Yacute Thorn germandbls agrave aacute acircumflex atilde adieresis aring ae ccedilla egrave eacute ecircumflex edieresis igrave iacute icircumflex idieresis eth ntilde ograve oacute ocircumflex otilde odieresis divide oslash ugrave uacute ucircumflex udieresis yacute thorn ydieresis");
        return values;
    }
    private static void fill(Object[] values,int start,String names){
        for(String name:names.split(" ")) values[start++]=new Interpreter.Name(name);
    }
}
