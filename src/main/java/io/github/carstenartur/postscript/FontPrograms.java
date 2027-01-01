package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.State;
import java.util.*;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/**
 * Type 1 input and job-local caches for native, indexed and embedded glyphs.
 *
 * PLRM §§5.5 and 5.8 describe caching and the additional base font types. Indexing the cache by
 * the decoded face keeps equal glyph indices in different designs separate.
 */
final class FontPrograms {
    private final State state;
    private final Interpreter outer;
    private Lexer.Cursor encryptedInput;

    FontPrograms(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    void execute(int depth){
        Object file=FileView.forReading(state.pop());
        if(encryptedInput!=null||depth>=ExecutionStack.HARD_DEPTH-1)throw error("limitcheck");
        if(state.dictionaries.size()>=state.maxDictStack)throw error("dictstackoverflow");
        Lexer.Cursor source;
        if(file instanceof Lexer.Cursor cursor){
            if(cursor.fileClosed)throw error("ioerror");
            source=cursor;
        }
        else if(file instanceof DecodeFilter||file instanceof VirtualFile)
            source=new Lexer.Cursor(()->state.streams.readFile(file),outer.limit,outer.maxSourceChars);
        else if(file instanceof PsString bytes){
            state.readable(bytes);
            if(bytes.length()>outer.maxSourceChars)throw error("lexical limit");
            source=new Lexer.Cursor(bytes.reader(),outer.limit,outer.maxSourceChars);
        }else source=new Lexer.Cursor(state.textOperand(file),outer.limit,outer.maxSourceChars);
        var decoder=new EexecInput(source,state::tick);
        var filtered=new Lexer.Cursor(decoder::read,outer.limit,outer.maxSourceChars);
        var previous=state.input;
        var saved=new ArrayList<>(state.dictionaries);
        state.enter(state.system);
        encryptedInput=filtered;
        state.input=filtered;
        try{state.exitBoundary(()->state.runSource(filtered,depth+1));}
        finally{
            state.streams.closeFile(filtered);
            state.streams.resumeInput(previous);
            encryptedInput=null;
            state.restoreDictionaries(saved);
        }
    }

    private final Map<Dictionary,Type1FontProgram> nativeFonts=new IdentityHashMap<>();
    private record FaceKey(int index,Map<String,Double> axes){}
    private FaceKey faceKey(int index){
        if(!state.fontManager.currentFont.containsKey("VariationAxes"))return new FaceKey(index,Map.of());
        if(!(state.fontManager.currentFont.get("VariationAxes") instanceof Dictionary axes))throw error("typecheck: VariationAxes");
        state.readable(axes);if(axes.size()>32)throw error("limitcheck: VariationAxes");
        var values=new HashMap<String,Double>();
        for(var entry:axes.entrySet()){
            state.tick();if(!(entry.getKey() instanceof String key)||key.length()!=4)throw error("invalidfont: axis tag");
            values.put(key,number(entry.getValue()));
        }
        return new FaceKey(index,Map.copyOf(values));
    }
    private final Map<Object,Map<FaceKey,FontMetricsProvider.EmbeddedFont>> trueTypeFonts=new IdentityHashMap<>();
    private final Set<Dictionary> fontDependencies=Collections.newSetFromMap(new IdentityHashMap<>());
    void dependOn(Dictionary target){fontDependencies.add(target);}
    void invalidateFontDictionary(Dictionary target){if(fontDependencies.contains(target))clearNativeFonts();}
    private final Map<FontMetricsProvider.EmbeddedFont,Map<Long,FontMetricsProvider.Glyph>> outlinesByFace=new IdentityHashMap<>();
    private final Map<FontSetProgram,Map<Integer,FontMetricsProvider.Glyph>> indexedGlyphs=new IdentityHashMap<>();
    private int sfntCount;
    int faceCount(){return nativeFonts.size()+sfntCount+indexedGlyphs.size();}
    void clearNativeFonts(){
        state.glyphBudget.reset(state.fontCache.size(),state.fontCache.upper());
        state.glyphBudget.retain(state.cmaps.bitmapCache,state.stencils);
        if(!nativeFonts.isEmpty())nativeFonts.clear();
        if(!trueTypeFonts.isEmpty())trueTypeFonts.clear();
        if(!outlinesByFace.isEmpty())outlinesByFace.clear();
        if(!indexedGlyphs.isEmpty())indexedGlyphs.clear();
        if(!fontDependencies.isEmpty())fontDependencies.clear();
        sfntCount=0;
    }
    private byte[] fontBytes(Object value){
        if(value instanceof PsString string){
            if(string.length()>state.remaining)throw error("execution limit");
            state.remaining-=string.length();
            var result=new byte[string.length()];
            string.copyTo(0,result,0,result.length);
            return result;
        }
        String text=state.internalText(value);byte[] bytes=new byte[text.length()];
        for(int i=0;i<bytes.length;i++){state.tick();bytes[i]=(byte)text.charAt(i);}
        return bytes;
    }
    Type1FontProgram nativeFont(){
        if(!(state.fontManager.currentFont.get("CharStrings") instanceof Dictionary chars)||state.fontManager.hostFamilies.containsKey(chars))return null;
        // Fonts can share CharStrings and supply different Private/Subrs.
        var font=state.fontManager.currentFont;
        var cached=nativeFonts.get(font);
        if(cached!=null)return cached;
        if(faceCount()>=GlyphBudget.FACE_LIMIT)clearNativeFonts();
        fontDependencies.add(font);fontDependencies.add(chars);
        if(state.fontManager.currentFont.get("Private") instanceof Dictionary priv)fontDependencies.add(priv);

        var glyphs=new HashMap<String,byte[]>();
        for(var entry:chars.entrySet()){state.tick();glyphs.put(encodedName(entry.getKey()),fontBytes(entry.getValue()));}
        var subrs=new ArrayList<byte[]>();int lenIV=4;
        if(state.fontManager.currentFont.get("Private") instanceof Dictionary priv){
            if(priv.containsKey("lenIV")){
                if(!(priv.get("lenIV") instanceof Double n)||!PsNumbers.integerRange(n)||n < -1)
                    throw error("invalidfont");
                lenIV=n.intValue();
            }
            if(priv.containsKey("Subrs")&&!(priv.get("Subrs") instanceof List<?>))throw error("invalidfont");
            if(priv.get("Subrs") instanceof List<?> list)for(Object item:list){state.tick();subrs.add(item instanceof String||item instanceof PsString?fontBytes(item):new byte[0]);}
        }
        var program=new Type1FontProgram(glyphs,subrs,lenIV,outer.limit,state.glyphBudget);nativeFonts.put(font,program);return program;
    }
    // CFF indices are local to the immutable face. Cache glyph space
    // before applying a reencoding, metric override, or derived matrix.
    FontMetricsProvider.Glyph indexedGlyph(FontSetProgram face,int glyph,boolean outline){
        var cache=indexedGlyphs.get(face);
        int key=outline?glyph:~glyph;
        if(glyph<0)throw error("invalidfont: FontSet glyph index");
        var result=cache==null?null:cache.get(key);
        if(result==null){
            result=face.glyph(glyph,outline,state::tick);
            if(cache==null&&faceCount()>=GlyphBudget.FACE_LIMIT)clearNativeFonts();
            if(state.glyphBudget.reserve(result.path().size()))
                indexedGlyphs.computeIfAbsent(face,unused->new HashMap<>()).put(key,result);
        }
        for(int i=result.path().size();i>0;i--)state.tick();
        return result;
    }

    FontMetricsProvider.Glyph embeddedGlyph(int glyph,boolean outline){
        if(!(state.fontManager.currentFont.get("sfnts") instanceof List<?> sfnts))throw error("invalidfont");
        int faceIndex=state.fontManager.currentFont.containsKey("FontIndex")?integer(state.fontManager.currentFont.get("FontIndex")):0;
        if(faceIndex<0||faceIndex>=128)throw error("invalidfont: font collection index");
        var faces=trueTypeFonts.computeIfAbsent(sfnts,unused->new HashMap<>());
        var selection=faceKey(faceIndex);
        var face=faces.get(selection);
        if(face==null){
            var data=new java.io.ByteArrayOutputStream();
            for(Object chunk:sfnts){
                byte[] bytes=fontBytes(chunk);
                // In Type 42 a split sfnt can carry an extra pad byte per odd string.
                int length=sfnts.size()>1&&bytes.length%2==1&&bytes[bytes.length-1]==0?bytes.length-1:bytes.length;
                if(length>outer.maxSourceChars-data.size())throw error("limitcheck: embedded font");
                data.write(bytes,0,length);
            }
            face=selection.axes().isEmpty()?outer.fontMetrics.embeddedTrueType(data.toByteArray(),faceIndex):
                    new PortableTrueType().instance(data.toByteArray(),faceIndex,selection.axes());
            if(faceCount()>=GlyphBudget.FACE_LIMIT){clearNativeFonts();faces=new HashMap<>();trueTypeFonts.put(sfnts,faces);}
            faces.put(selection,face);sfntCount++;
        }
        boolean vertical=integer(state.fontManager.currentFont.getOrDefault("WMode",0d))==1;
        int ppem=0;
        if(outline&&!vertical&&outer.rasterDevice!=null&&outer.fontMetrics.individualGlyphs()){
            var m=state.graphics.matrix().concat(state.matrix(state.fontManager.currentFont.get("FontMatrix")));
            double em=m.a()*outer.rasterDevice.pixelsPerPoint();
            if(Math.abs(m.b())+Math.abs(m.c())+Math.abs(m.a()-m.d())<1e-8
                    &&em>=1&&em<=256)ppem=(int)Math.rint(em);
        }
        long key=((long)ppem<<35)|((long)glyph<<2)|(vertical?2:0)|(outline?1:0);
        var cached=outlinesByFace.computeIfAbsent(face,unused->new HashMap<>());
        var result=cached.get(key);
        if(result==null){
            result=vertical?face.verticalGlyph(glyph,outline):ppem>0?face.rasterGlyph(glyph,ppem):face.glyph(glyph,outline);
            if(state.glyphBudget.reserve(result.path().size()))cached.put(key,result);
        }
        for(int n=result.path().size();n>0;n--)state.tick();
        return result;
    }
}
