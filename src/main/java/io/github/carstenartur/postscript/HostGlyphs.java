package io.github.carstenartur.postscript;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Map named glyphs to Unicode only for the host outline provider.
 *
 * PLRM §5.3 and Appendix E (§§E.5, E.12–E.13) define character names and Symbol codes. The
 * Unicode mapping belongs to the host, separate from the PostScript encoding vector.
 */
final class HostGlyphs {
    private HostGlyphs(){}
    // FontBBox in glyph units from the corresponding URW Base 35 AFM headers.
    static java.util.List<Object> bounds(String name){
        return switch(name){
            case "Courier" -> java.util.List.of(-161d,-317d,761d,933d);
            case "Courier-Bold" -> java.util.List.of(-161d,-393d,761d,1007d);
            case "Courier-Oblique" -> java.util.List.of(-161d,-317d,792d,933d);
            case "Courier-BoldOblique" -> java.util.List.of(-161d,-393d,844d,997d);
            case "Helvetica" -> java.util.List.of(-210d,-299d,1032d,1075d);
            case "Helvetica-Bold" -> java.util.List.of(-188d,-307d,1069d,1070d);
            case "Helvetica-Oblique" -> java.util.List.of(-144d,-284d,1154d,1070d);
            case "Helvetica-BoldOblique" -> java.util.List.of(-144d,-309d,1196d,1073d);
            case "Helvetica-Narrow" -> java.util.List.of(-144d,-285d,1000d,1072d);
            case "Helvetica-Narrow-Bold" -> java.util.List.of(-144d,-307d,1000d,1094d);
            case "Helvetica-Narrow-Oblique" -> java.util.List.of(-144d,-286d,1000d,1056d);
            case "Helvetica-Narrow-BoldOblique" -> java.util.List.of(-144d,-298d,1000d,1088d);
            case "Times-Roman" -> java.util.List.of(-168d,-281d,1000d,1053d);
            case "Times-Bold" -> java.util.List.of(-168d,-341d,1079d,1044d);
            case "Times-Italic" -> java.util.List.of(-169d,-270d,1085d,951d);
            case "Times-BoldItalic" -> java.util.List.of(-200d,-324d,1154d,972d);
            case "AvantGarde-Book" -> java.util.List.of(-144d,-260d,1151d,1019d);
            case "AvantGarde-BookOblique" -> java.util.List.of(-144d,-260d,1275d,1023d);
            case "AvantGarde-Demi" -> java.util.List.of(-144d,-279d,1248d,1083d);
            case "AvantGarde-DemiOblique" -> java.util.List.of(-144d,-292d,1281d,1099d);
            case "Bookman-Light" -> java.util.List.of(-188d,-290d,1266d,1034d);
            case "Bookman-LightItalic" -> java.util.List.of(-228d,-281d,1269d,1003d);
            case "Bookman-Demi" -> java.util.List.of(-194d,-306d,1346d,1093d);
            case "Bookman-DemiItalic" -> java.util.List.of(-231d,-335d,1333d,1074d);
            case "NewCenturySchlbk-Roman" -> java.util.List.of(-217d,-302d,1118d,1116d);
            case "NewCenturySchlbk-Bold" -> java.util.List.of(-186d,-372d,1210d,1170d);
            case "NewCenturySchlbk-Italic" -> java.util.List.of(-166d,-329d,1200d,1090d);
            case "NewCenturySchlbk-BoldItalic" -> java.util.List.of(-170d,-371d,1277d,1140d);
            case "Palatino-Roman" -> java.util.List.of(-166d,-283d,1080d,1109d);
            case "Palatino-Bold" -> java.util.List.of(-152d,-301d,1115d,1120d);
            case "Palatino-Italic" -> java.util.List.of(-170d,-305d,1102d,1098d);
            case "Palatino-BoldItalic" -> java.util.List.of(-170d,-314d,1134d,1107d);
            case "Symbol" -> java.util.List.of(-180d,-293d,1090d,1010d);
            case "ZapfDingbats" -> java.util.List.of(-1d,-144d,981d,819d);
            case "ZapfChancery-MediumItalic" -> java.util.List.of(-145d,-300d,1148d,947d);
            default -> throw new IllegalArgumentException("invalidfont");
        };
    }
    private static final String[] GREEK=("Alpha Beta Chi Delta Epsilon Phi Gamma Eta Iota theta1 Kappa Lambda Mu Nu Omicron Pi Theta Rho Sigma Tau Upsilon sigma1 Omega Xi Psi Zeta "+
            "alpha beta chi delta epsilon phi gamma eta iota phi1 kappa lambda mu nu omicron pi theta rho sigma tau upsilon omega1 omega xi psi zeta").split(" ");
    private static final String LETTERS="ΑΒΧΔΕΦΓΗΙϑΚΛΜΝΟΠΘΡΣΤΥςΩΞΨΖαβχδεφγηιϕκλμνοπθρστυϖωξψζ";
    private static final String[] MATH=("universal existential suchthat asteriskmath minus congruent therefore perpendicular radicalex similar "+
            "Euro Upsilon1 minute lessequal fraction infinity florin club diamond heart spade arrowboth arrowleft arrowup arrowright arrowdown "+
            "degree plusminus second greaterequal multiply proportional partialdiff bullet divide notequal equivalence approxequal ellipsis arrowvertex arrowhorizex carriagereturn "+
            "aleph Ifraktur Rfraktur weierstrass circlemultiply circleplus emptyset intersection union propersuperset reflexsuperset notsubset propersubset reflexsubset element notelement "+
            "angle gradient registerserif copyrightserif trademarkserif product radical dotmath logicalnot logicaland logicalor arrowdblboth arrowdblleft arrowdblup arrowdblright arrowdbldown "+
            "lozenge angleleft registersans copyrightsans trademarksans summation parenlefttp parenleftex parenleftbt bracketlefttp bracketleftex bracketleftbt bracelefttp braceleftmid braceleftbt braceex "+
            ".notdef angleright integral integraltp integralex integralbt parenrighttp parenrightex parenrightbt bracketrighttp bracketrightex bracketrightbt bracerighttp bracerightmid bracerightbt").split(" ");
    private static final String OPERATORS="∀∃∋∗−≅∴⊥\uf8e5∼€ϒ′≤⁄∞ƒ♣♦♥♠↔←↑→↓°±″≥×∝∂•÷≠≡≈…\uf8e6\uf8e7↵ℵℑℜ℘⊗⊕∅∩∪⊃⊇⊄⊂⊆∈∉∠∇®©™∏√⋅¬∧∨⇔⇐⇑⇒⇓"+
            "◊〈®©™∑⎛⎜⎝⎡⎢⎣⎧⎨⎩⎪�〉∫⌠⎮⌡⎞⎟⎠⎤⎥⎦⎫⎬⎭";
    private static final int[] PUNCTUATION={34,36,39,42,45,64,92,94,96,126};
    private static final Map<String,String> UNICODE=build();
    private static Map<String,String> build(){
        var values=new HashMap<String,String>();
        var latin=Latin1Encoding.create();
        for(int i=32;i<256;i++){
            if(i>=127&&i<160)continue;
            var glyph=(Interpreter.Name)latin.get(i);
            values.putIfAbsent(glyph.text(),Character.toString((char)i));
        }
        for(int i=0;i<GREEK.length;i++)values.putIfAbsent(GREEK[i],LETTERS.substring(i,i+1));
        String[] names="dagger daggerdbl ff ffi ffl dotlessi dotlessj perthousand quotesinglbase quotedblbase guilsinglleft guilsinglright minus hyphen quoteleft quoteright quotesingle quotedblleft quotedblright endash emdash bullet ellipsis fi fl fraction slash integral partialdiff infinity radical lessequal greaterequal notequal approxequal summation product arrowright arrowleft arrowup arrowdown Lslash lslash OE oe grave circumflex tilde breve dotaccent ring hungarumlaut ogonek caron Scaron scaron Zcaron zcaron Ydieresis trademark Euro".split(" ");
        String symbols="†‡ﬀﬃﬄıȷ‰‚„‹›−-‘’'“”–—•…ﬁﬂ⁄/∫∂∞√≤≥≠≈∑∏→←↑↓ŁłŒœ`ˆ˜˘˙˚˝˛ˇŠšŽžŸ™€";
        for(int i=0;i<names.length;i++)values.put(names[i],symbols.substring(i,i+1));
        for(int i=0;i<MATH.length;i++)if(!MATH[i].equals(".notdef"))values.put(MATH[i],OPERATORS.substring(i,i+1));
        return Map.copyOf(values);
    }
    static String text(String name){return UNICODE.get(name);}
    static Set<String> names(){return UNICODE.keySet();}
    static PsArray symbol(){
        var result=StandardEncoding.create();
        for(int i=0;i<GREEK.length;i++)result.set((i<26?65:97)+i%26,new Interpreter.Name(GREEK[i]));
        for(int i=0;i<MATH.length;i++){
            int position=i<PUNCTUATION.length?PUNCTUATION[i]:160+i-PUNCTUATION.length;
            result.set(position,new Interpreter.Name(MATH[i]));
        }
        return result;
    }
}
