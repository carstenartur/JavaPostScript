package io.github.carstenartur.postscript;

import java.util.List;
import java.util.function.Consumer;

/**
 * Big-endian CIDFontType 2 entries in one string or a sequence of string blocks.
 *
 * PLRM §5.11.3, Table 5.17 specifies GDBytes per TrueType glyph index and whole entries
 * in each string. This reader also accepts entries split across consecutive strings.
 */
final class CidGlyphMap {
    private CidGlyphMap(){}
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("invalidfont: CIDMap");}
    static int lookup(Object map,int index,int width,Consumer<Object> readable,Runnable tick){
        if(width<1||width>4||index<0)throw invalid();
        long skip=(long)index*width;
        int left=width;
        long glyph=0;
        var blocks=map instanceof List<?> list?list:List.of(map);
        for(Object block:blocks){
            tick.run();
            readable.accept(block);
            int length;
            if(block instanceof PsString bytes)length=bytes.length();
            else if(block instanceof String text)length=text.length();
            else throw invalid();
            if(skip>=length){skip-=length;continue;}
            for(int i=(int)skip;i<length;i++){
                int value=block instanceof PsString bytes?bytes.get(i):((String)block).charAt(i);
                if(value>255)throw invalid();
                glyph=glyph*256+value;
                if(--left==0){
                    if(glyph>Integer.MAX_VALUE)throw invalid();
                    return (int)glyph;
                }
            }
            skip=0;
        }
        throw invalid();
    }
}
