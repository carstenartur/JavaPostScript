package io.github.carstenartur.postscript;

/**
 * Adobe StandardEncoding glyph names, not an operating-system font mapping.
 *
 * PLRM §5.3 and Appendix E.6 define the code positions. Adobe Type 1 Font Format v1.1 §6.4 uses
 * these positions for seac components even if a font has been re-encoded.
 */
final class StandardEncoding {
    private StandardEncoding(){}
    private static final String[] NAMES=String.join(" ",
        ".notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef",
        ".notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef",
        "space exclam quotedbl numbersign dollar percent ampersand quoteright parenleft parenright asterisk plus comma hyphen period slash",
        "zero one two three four five six seven eight nine colon semicolon less equal greater question",
        "at A B C D E F G H I J K L M N O",
        "P Q R S T U V W X Y Z bracketleft backslash bracketright asciicircum underscore",
        "quoteleft a b c d e f g h i j k l m n o",
        "p q r s t u v w x y z braceleft bar braceright asciitilde .notdef",
        ".notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef",
        ".notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef",
        ".notdef exclamdown cent sterling fraction yen florin section currency quotesingle quotedblleft guillemotleft guilsinglleft guilsinglright fi fl",
        ".notdef endash dagger daggerdbl periodcentered .notdef paragraph bullet quotesinglbase quotedblbase quotedblright guillemotright ellipsis perthousand .notdef questiondown",
        ".notdef grave acute circumflex tilde macron breve dotaccent dieresis .notdef ring cedilla .notdef hungarumlaut ogonek caron",
        "emdash .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef .notdef",
        ".notdef AE .notdef ordfeminine .notdef .notdef .notdef .notdef Lslash Oslash OE ordmasculine .notdef .notdef .notdef .notdef",
        ".notdef ae .notdef .notdef .notdef dotlessi .notdef .notdef lslash oslash oe germandbls .notdef .notdef .notdef .notdef").split(" ");
    private static final java.util.Set<String> COMPONENTS=java.util.Set.copyOf(java.util.Arrays.asList(NAMES));
    static boolean componentName(String name){return !name.equals(".notdef")&&COMPONENTS.contains(name);}
    static String component(double code){
        if(!PsNumbers.integral(code)||code<0||code>255||NAMES[(int)code].equals(".notdef"))
            throw new IllegalArgumentException("invalidfont: seac component");
        return NAMES[(int)code];
    }
    // Names are immutable. Each interpreter still owns a separate vector.
    private static final Object[] TEMPLATE=template();
    private static Object[] template(){
        Object[] names=new Object[NAMES.length];
        for(int i=0;i<names.length;i++)names[i]=new Interpreter.Name(NAMES[i]);
        return names;
    }
    static PsArray create(){return new PsArray(TEMPLATE.clone());}
}
