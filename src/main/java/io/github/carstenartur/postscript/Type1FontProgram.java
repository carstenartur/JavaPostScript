package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable snapshot of Type 1 glyph programs, independent of PostScript VM.
 *
 * Adobe Type 1 Font Format v1.1 §§5.12, 6, 7.3 and 8 describe lenIV, CharStrings and shared
 * Subrs. A cached glyph belongs to this snapshot.
 */
final class Type1FontProgram {
    private final Map<String,byte[]> glyphs;
    private final List<byte[]> subrs;
    private final int limit;
    private final Map<String,Type1Outline.Glyph> cache=new HashMap<>();
    private int cachedSegments;
    private static final int MAX_CACHED_GLYPHS=256;
    private GlyphBudget budget;
    Type1FontProgram(Map<String,byte[]> glyphs,List<byte[]> subrs,int lenIV,int limit,GlyphBudget budget){
        this(glyphs,subrs,lenIV,limit,true);this.budget=budget;
    }
    private final boolean cacheEnabled;
    Type1FontProgram(Map<String,byte[]> glyphs,List<byte[]> subrs,int lenIV,int limit){
        this(glyphs,subrs,lenIV,limit,true);
    }
    Type1FontProgram(Map<String,byte[]> glyphs,List<byte[]> subrs,int lenIV,int limit,boolean cacheEnabled){
        this.cacheEnabled=cacheEnabled;
        if(lenIV < -1 || limit<0)throw new IllegalArgumentException("font program limit");
        this.limit=limit;
        int remaining=limit;
        var decoded=new HashMap<String,byte[]>();
        for(var entry:glyphs.entrySet()){
            byte[] data=entry.getValue();
            if(data.length>remaining)throw new IllegalArgumentException("font program limit");
            remaining-=data.length;decoded.put(entry.getKey(),decode(data,lenIV,limit));
        }
        var routines=new ArrayList<byte[]>();
        for(byte[] data:subrs){
            if(data.length>remaining)throw new IllegalArgumentException("font program limit");
            // Sparse Subrs arrays have unused slots. Preserve their indices and
            // let the outline reader reject a call to a missing subroutine.
            remaining-=data.length;routines.add(data.length==0?new byte[0]:decode(data,lenIV,limit));
        }
        this.glyphs=Map.copyOf(decoded);this.subrs=List.copyOf(routines);
    }
    private static byte[] decode(byte[] data,int lenIV,int limit){
        return lenIV==-1?data.clone():Type1Cipher.decrypt(data,Type1Cipher.CHARSTRING_SEED,lenIV,limit);
    }
    synchronized Type1Outline.Glyph glyph(String name){
        byte[] data=glyphs.get(name);
        if(data==null){name=".notdef";data=glyphs.get(name);}
        if(data==null)throw new IllegalArgumentException("invalidfont: undefined glyph: "+name);
        var cached=cache.get(name);
        if(cached!=null)return cached;
        Type1Outline.Glyph glyph;
        try{
            glyph=Type1Outline.decode(data,subrs,limit,glyphs);
        }catch(IllegalArgumentException ex){
            // Preserve hard limits. Malformed glyph data is a language error.
            String message=ex.getMessage();
            if(message==null||message.contains("limit")||message.startsWith("invalidfont"))throw ex;
            throw new IllegalArgumentException("invalidfont: "+message,ex);
        }
        if(cacheEnabled&&cache.size()<MAX_CACHED_GLYPHS&&glyph.path().size()<=limit-cachedSegments&&(budget==null||budget.reserve(glyph.path().size()))){cache.put(name,glyph);cachedSegments+=glyph.path().size();}
        return glyph;
    }
}
