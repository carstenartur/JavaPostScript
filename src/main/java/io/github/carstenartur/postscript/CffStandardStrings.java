package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;

/** CFF1 predefined string identifiers, glyph orders and Expert code space.
 * Derived from Adobe Technical Note 5176 §§10, 12, 13 and appendices A–C. */
final class CffStandardStrings {
    private CffStandardStrings(){}

    private static final List<String> LATIN=isoAdobe();
    private static final List<String> STANDARD=standard();
    private static final List<String> EXPERT=expert(false);
    private static final List<String> SUBSET=expert(true);

    static String name(int sid){return STANDARD.get(sid);}

    static List<String> charset(int id){
        return switch(id){
            case 0 -> LATIN;
            case 1 -> EXPERT;
            case 2 -> SUBSET;
            default -> throw new IllegalArgumentException("invalidfont: CFF charset");
        };
    }

    // The first 229 strings are in ISOAdobe glyph order, starting at .notdef.
    private static List<String> isoAdobe(){
        var names=new ArrayList<String>();
        names.add(".notdef");
        for(var value:StandardEncoding.create()){
            String name=((Interpreter.Name)value).text();
            if(!name.equals(".notdef"))names.add(name);
        }
        var latin=Latin1Encoding.create();
        for(int code:new int[]{185,172,181,0,208,189,177,222,188,247,166,176,254,190,178,174,45,240,215,179,169})
            names.add(code==0?"trademark":((Interpreter.Name)latin.get(code)).text());
        var accents=new java.util.TreeSet<String>();
        for(int code=192;code<256;code++){
            String name=((Interpreter.Name)latin.get(code)).text();
            if(!names.contains(name))accents.add(name);
        }
        accents.addAll(List.of("Scaron","scaron","Ydieresis","Zcaron","zcaron"));
        names.addAll(accents);
        return List.copyOf(names);
    }

    private static void variants(List<String> names,String suffix,String roots){
        for(String root:roots.split(" "))names.add(root+suffix);
    }

    private static List<String> standard(){
        var names=new ArrayList<>(LATIN);
        var latin=Latin1Encoding.create();
        variants(names,"small","exclam Hungarumlaut");
        names.addAll(List.of("dollaroldstyle","dollarsuperior","ampersandsmall","Acutesmall"));
        variants(names,"superior","parenleft parenright");
        names.addAll(List.of("twodotenleader","onedotenleader"));
        for(int i=17;i<=26;i++)names.add(LATIN.get(i)+"oldstyle");
        names.addAll(List.of("commasuperior","threequartersemdash","periodsuperior","questionsmall"));
        variants(names,"superior","a b cent d e i l m n o r s t");
        names.addAll(List.of("ff","ffi","ffl"));
        variants(names,"inferior","parenleft parenright");
        names.addAll(List.of("Circumflexsmall","hyphensuperior","Gravesmall"));
        for(char letter='A';letter<='Z';letter++)names.add(letter+"small");
        names.addAll(List.of("colonmonetary","onefitted","rupiah","Tildesmall","exclamdownsmall","centoldstyle"));
        variants(names,"small","Lslash Scaron Zcaron Dieresis Breve Caron Dotaccent Macron");
        names.addAll(List.of("figuredash","hypheninferior"));
        variants(names,"small","Ogonek Ring Cedilla questiondown");
        variants(names,"","oneeighth threeeighths fiveeighths seveneighths onethird twothirds");
        // One, two and three superior already occur in the Latin set.
        for(int i=17;i<=26;i++)if(i==17||i>=21)names.add(LATIN.get(i)+"superior");
        for(int i=17;i<=26;i++)names.add(LATIN.get(i)+"inferior");
        variants(names,"inferior","cent dollar period comma");
        for(int code=192;code<=222;code++){
            String base=code==215?"OE":((Interpreter.Name)latin.get(code)).text();
            names.add(base+"small");
        }
        names.add("Ydieresissmall");
        for(int i=0;i<4;i++)names.add("001.00"+i);
        variants(names,"","Black Bold Book Light Medium Regular Roman Semibold");
        return List.copyOf(names);
    }

    // ExpertSubset omits small capitals, most accents and ornaments
    // while retaining the same relative order as the Expert charset.
    private static List<String> expert(boolean subset){
        var names=new ArrayList<String>();
        names.add(name(0));
        names.add(name(1));
        for(int sid=229;sid<=378;sid++){
            switch(sid){
                case 239 -> names.addAll(List.of(name(13),name(14),name(15),name(99)));
                case 249 -> names.addAll(List.of(name(27),name(28)));
                case 267 -> names.addAll(List.of(name(109),name(110)));
                case 319 -> names.addAll(List.of(name(158),name(155),name(163)));
                case 327 -> names.addAll(List.of(name(150),name(164),name(169)));
                default -> { }
            }
            if(!subset||inSubset(sid))names.add(name(sid));
        }
        return List.copyOf(names);
    }

    private static boolean inSubset(int sid){
        return sid==231||sid==232||sid>=235&&sid<=251||sid>=253&&sid<=270
                ||sid==272||sid>=300&&sid<=302||sid==305||sid==314||sid==315||sid>=320&&sid<=346;
    }

    // Occupied byte codes follow Expert order even for fonts using
    // another charset. Return a fresh editable vector to the loader.
    static PsArray expertEncoding(){
        int[] spans={32,34,36,63,65,69,73,73,76,79,82,84,86,91,93,126,
                161,163,166,170,172,172,175,175,178,179,182,184,188,197,200,255};
        Object[] codes=new Object[256];
        java.util.Arrays.fill(codes,new Interpreter.Name(".notdef"));
        int glyph=1;
        for(int i=0;i<spans.length;i+=2){
            for(int code=spans[i];code<=spans[i+1];code++)
                codes[code]=new Interpreter.Name(EXPERT.get(glyph++));
        }
        return new PsArray(codes);
    }
}
