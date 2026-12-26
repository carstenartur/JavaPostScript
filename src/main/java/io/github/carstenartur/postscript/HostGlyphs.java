package io.github.carstenartur.postscript;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Map named glyphs to Unicode only for the host outline provider. */
final class HostGlyphs {
    private HostGlyphs(){}
    private static final String[] GREEK=("Alpha Beta Chi Delta Epsilon Phi Gamma Eta Iota theta1 Kappa Lambda Mu Nu Omicron Pi Theta Rho Sigma Tau Upsilon sigma1 Omega Xi Psi Zeta "+
            "alpha beta chi delta epsilon phi gamma eta iota phi1 kappa lambda mu nu omicron pi theta rho sigma tau upsilon omega1 omega xi psi zeta").split(" ");
    private static final String LETTERS="ΑΒΧΔΕΦΓΗΙϑΚΛΜΝΟΠΘΡΣΤΥςΩΞΨΖαβχδεφγηιϕκλμνοπθρστυϖωξψζ";
    private static final String[] MATH=("universal existential suchthat asteriskmath minus congruent therefore perpendicular radicalex similar "+
            "Euro Upsilon1 minute lessequal fraction infinity florin club diamond heart spade arrowboth arrowleft arrowup arrowright arrowdown "+
            "degree plusminus second greaterequal multiply proportional partialdiff bullet divide notequal equivalence approxequal ellipsis arrowvertex arrowhorizex carriagereturn "+
            "aleph Ifraktur Rfraktur weierstrass circlemultiply circleplus emptyset intersection union propersuperset reflexsuperset notsubset propersubset reflexsubset element notelement "+
            "angle gradient registerserif copyrightserif trademarkserif product radical dotmath logicalnot logicaland logicalor arrowdblboth arrowdblleft arrowdblup arrowdblright arrowdbldown").split(" ");
    private static final String OPERATORS="∀∃∋∗−≅∴⊥\uf8e5∼€ϒ′≤⁄∞ƒ♣♦♥♠↔←↑→↓°±″≥×∝∂•÷≠≡≈…\uf8e6\uf8e7↵ℵℑℜ℘⊗⊕∅∩∪⊃⊇⊄⊂⊆∈∉∠∇®©™∏√⋅¬∧∨⇔⇐⇑⇒⇓";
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
        for(int i=0;i<GREEK.length;i++)values.put(GREEK[i],LETTERS.substring(i,i+1));
        String[] names="minus hyphen quoteleft quoteright quotesingle quotedblleft quotedblright endash emdash bullet ellipsis fi fl fraction slash integral partialdiff infinity radical lessequal greaterequal notequal approxequal summation product arrowright arrowleft arrowup arrowdown".split(" ");
        String symbols="−-‘’'“”–—•…ﬁﬂ⁄/∫∂∞√≤≥≠≈∑∏→←↑↓";
        for(int i=0;i<names.length;i++)values.put(names[i],symbols.substring(i,i+1));
        for(int i=0;i<MATH.length;i++)values.put(MATH[i],OPERATORS.substring(i,i+1));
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
