package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.arrayItems;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Per-job font directories, registration, derivation and selection. */
final class FontManager {
    private final State state;
    private final LanguageLevel languageLevel;

    FontManager(State state,LanguageLevel languageLevel){
        this.state=state;
        this.languageLevel=languageLevel;
        fonts.shared=globalFonts;
    }

    // PLRM §§3.7.2 and 8.2. A reference to the local FontDirectory must
    // keep seeing changes to both layers, including VM undo operations.
    static final class FontLayer extends Dictionary {
        private static final long serialVersionUID=1L;
        private final Dictionary visible;
        private final Dictionary local;
        private Dictionary shared;
        FontLayer(Dictionary visible,Dictionary local){
            this.visible=visible;
            this.local=local;
        }
        @Override public Object put(Object key,Object value){
            var old=super.put(key,value);
            if(local==null||!local.containsKey(key))visible.put(key,value);
            return old;
        }
        @Override public Object remove(Object key){
            var old=super.remove(key);
            if(shared!=null&&shared.containsKey(key))visible.put(key,shared.get(key));
            else if(local==null||!local.containsKey(key))visible.remove(key);
            return old;
        }
    }
    final Dictionary visibleFonts=new Dictionary();
    final FontLayer fonts=new FontLayer(visibleFonts,null);
    final FontLayer globalFonts=new FontLayer(visibleFonts,fonts);
    Dictionary currentFont,rootFont,initialFont;
    void finishBuiltInFont(Dictionary font){
        if(languageLevel!=LanguageLevel.COMPATIBILITY){
            font.put("FID",new FontId());
            font.registeredFont=true;
        }
        font.readOnly=true;
    }
    // PLRM §8.2, definefont. A dictionary copy inherits entries but
    // does not inherit the registration of its source.
    private void defineFont(){
        Object value=state.pop(),key=state.pop();
        if(!(value instanceof Dictionary font))throw error("typecheck");
        Object name=state.lookupKey(key);
        boolean explicit=languageLevel!=LanguageLevel.COMPATIBILITY;
        boolean shared=explicit?state.globalAllocation:state.globalObject(font);
        if(shared)state.checkEntry(globalFonts,name,font);
        if(explicit)prepareFont(font);
        else if(!font.containsKey("FontType")||!font.containsKey("FontMatrix"))throw error("invalidfont");
        registerFont(name,font,shared);
        state.clearNativeFonts();
        state.makeReadonly(font);
        state.push(font);
    }
    void prepareFont(Dictionary font){
        state.readable(font);
        if(!font.registeredFont)validateFont(font);
        installFontId(font);
        if(Double.valueOf(4).equals(font.get("CIDFontType")))state.cmaps.defineBitmapFont(font);
    }
    void registerFont(Object name,Dictionary font,boolean shared){
        if(shared){
            // PLRM §8.2, defineresource. A new global definition supersedes
            // the local binding. Its removal is itself subject to VM undo.
            if(languageLevel!=LanguageLevel.COMPATIBILITY&&fonts.containsKey(name))
                state.mutations.remove(fonts,name);
            globalFonts.put(name,font);
        }else state.mutations.put(fonts,name,font);
    }
    private static int fontInteger(Object value){
        if(!(value instanceof Double n)||!PsNumbers.integerRange(n))throw error("invalidfont");
        return n.intValue();
    }
    private void fontVector(Object value,int size){
        if(!(value instanceof List<?>||value instanceof Procedure))throw error("invalidfont");
        state.readable(value);
        var items=arrayItems(value);
        if(items.size()!=size)throw error("invalidfont");
        for(Object item:items)if(!PsNumbers.numeric(item))throw error("invalidfont");
    }
    private void validateFont(Dictionary font){
        int level=languageLevel.number();
        int required=fontInteger(font.getOrDefault("LanguageLevel",1d));
        int mode=fontInteger(font.getOrDefault("WMode",0d));
        if(required<1||required>level||mode<0||mode>1)throw error("invalidfont");
        if(font.containsKey("CIDFontType")){
            registerCidFont(font,level);
            return;
        }
        int type=fontInteger(font.get("FontType"));
        fontVector(font.get("FontMatrix"),6);
        if(!(font.get("Encoding") instanceof List<?> encoding))throw error("invalidfont");
        state.readable(encoding);
        if(type==0){
            if(level<2)throw error("invalidfont");
            validateComposite(font,encoding);
            return;
        }
        fontVector(font.get("FontBBox"),4);
        switch(type){
            case 3 -> {
                boolean byCode=font.get("BuildChar") instanceof Procedure;
                boolean byName=font.get("BuildGlyph") instanceof Procedure;
                if(!byCode&&(!byName||level==1))throw error("invalidfont");
                if(font.containsKey("BuildChar")&&!byCode||font.containsKey("BuildGlyph")&&!byName)
                    throw error("invalidfont");
            }
            case 1,2,14,42 -> {
                if(type!=1&&level<3||!(font.get("CharStrings") instanceof Dictionary chars))
                    throw error("invalidfont");
                if(type==1){
                    int paint=fontInteger(font.getOrDefault("PaintType",0d));
                    if(paint!=0&&paint!=2)throw error("invalidfont");
                    Object width=font.getOrDefault("StrokeWidth",0d);
                    if(paint==2&&(!PsNumbers.numeric(width)||number(width)<0))throw error("invalidfont");
                }
                // Re-encoding must preserve the program that gives meaning to the indices.
                if((type==2||type==14)&&(chars.indexedProgram==null||chars.indexedProgram.fontType()!=type))
                    throw error("invalidfont");
                if(type==42&&!(font.get("sfnts") instanceof List<?>))throw error("invalidfont");
                if(type==1&&!hostFamilies.containsKey(chars)&&!(font.get("Private") instanceof Dictionary))
                    throw error("invalidfont");
            }
            default -> throw error("invalidfont");
        }
    }
    private void validateComposite(Dictionary font,List<?> encoding){
        int map=fontInteger(font.get("FMapType"));
        if(!(font.get("FDepVector") instanceof List<?> children)||children.isEmpty()||encoding.isEmpty())
            throw error("invalidfont");
        state.readable(children);
        for(Object item:children){
            state.tick();
            if(!(item instanceof Dictionary child)||!child.registeredFont&&!child.definedBitmapFont)
                throw error("invalidfont");
            if(Double.valueOf(0).equals(child.get("FontType"))){
                int nested=fontInteger(child.get("FMapType"));
                if(nested==7||nested==8||nested==3&&map!=3&&map!=7)throw error("invalidfont");
            }
        }
        for(Object item:encoding){
            state.tick();
            int index=fontInteger(item);
            if(index<0||index>=children.size())throw error("invalidfont");
        }
        switch(map){
            case 2,4,5 -> { /* fixed-width mapping */ }
            case 3,7 -> fontDefault(font,"EscChar",255);
            case 6 -> {if(!(font.get("SubsVector") instanceof PsString))throw error("invalidfont");}
            case 8 -> {
                int in=fontByte(font,"ShiftIn",15),out=fontByte(font,"ShiftOut",14);
                if(in==out)throw error("invalidfont");
                fontDefault(font,"ShiftIn",in);
                fontDefault(font,"ShiftOut",out);
            }
            case 9 -> {if(!(font.get("__CMapData") instanceof CMapIndex))throw error("invalidfont");}
            default -> throw error("invalidfont");
        }
    }
    private void fontDefault(Dictionary font,String name,int fallback){
        if(!font.containsKey(name))state.putDictionary(font,name,(double)fallback);
        else fontByte(font,name,fallback);
    }
    private void registerCidFont(Dictionary font,int level){
        if(level<3)throw error("invalidfont");
        int cid=fontInteger(font.get("CIDFontType"));
        fontVector(font.get("FontBBox"),4);
        if(cid!=0||font.containsKey("FontMatrix"))fontVector(font.get("FontMatrix"),6);
        if(cid!=4&&(!(font.get("CIDFontName") instanceof Name)||!(font.get("CIDSystemInfo") instanceof Dictionary)))
            throw error("invalidfont");
        int type=switch(cid){
            case 0 -> {
                prepareTypeZeroCid(font);
                yield 9;
            }
            case 1 -> {
                if(!(font.get("BuildGlyph") instanceof Procedure))throw error("invalidfont");
                yield 10;
            }
            case 2 -> {
                if(fontInteger(font.get("FontType"))!=42||!(font.get("sfnts") instanceof List<?>)
                        ||!font.containsKey("CIDMap"))throw error("invalidfont");
                yield 11;
            }
            case 4 -> 32;
            default -> throw error("invalidfont");
        };
        state.putDictionary(font,"FontType",(double)type);
    }

    // PLRM Tables 5.13 and 5.14. Validate before changing any shared FD dictionary.
    private void prepareTypeZeroCid(Dictionary font){
        int count=fontInteger(font.get("CIDCount"));
        int gd=fontInteger(font.get("GDBytes")),fd=fontInteger(font.get("FDBytes"));
        if(count<1||count>65536||gd<1||gd>4||fd<0||fd>4||fontInteger(font.get("CIDMapOffset"))<0)
            throw error("invalidfont: CID offsets");
        if(font.containsKey("GlyphDirectory")){
            if(state.cmaps.directoryEntry(font,0)==null)throw error("invalidfont: missing CID 0");
        }else if(!font.containsKey("GlyphData"))throw error("invalidfont: GlyphData");
        if(!(font.get("FDArray") instanceof List<?> entries)||entries.isEmpty())throw error("invalidfont: FDArray");
        state.readable(entries);
        boolean normalize=!font.containsKey("FontMatrix");
        var seen=Collections.newSetFromMap(new IdentityHashMap<Dictionary,Boolean>());
        var adjustments=new ArrayList<Dictionary>();
        for(Object item:entries){
            state.tick();
            if(!(item instanceof Dictionary child))throw error("invalidfont: FDArray");
            state.readable(child);
            if(!(child.get("Private") instanceof Dictionary))throw error("invalidfont: Private");
            fontVector(child.get("FontMatrix"),6);
            if(normalize&&seen.add(child)){
                state.writable(child);
                adjustments.add(child);
            }
        }
        if(normalize)normalizeCidMatrices(font,adjustments);
    }

    // PLRM p. 375. Keep the composed transform unchanged, including translations.
    private void normalizeCidMatrices(Dictionary font,List<Dictionary> children){
        state.writable(font);
        var scale=new GraphicsModel.Matrix(1000,0,0,1000,0,0);
        var matrices=new ArrayList<PsArray>();
        for(var child:children){
            var matrix=scale.concat(state.matrix(child.get("FontMatrix")));
            var adjusted=fontArray(state.matrixComponents(matrix));
            state.checkEntry(child,"FontMatrix",adjusted);
            matrices.add(adjusted);
        }
        state.putDictionary(font,"FontMatrix",fontArray(.001,0d,0d,.001,0d,0d));
        for(int i=0;i<children.size();i++)state.putDictionary(children.get(i),"FontMatrix",matrices.get(i));
    }
    private void installFontId(Dictionary font){
        if(languageLevel==LanguageLevel.LEVEL_1&&font.containsKey("FID"))throw error("invalidfont");
        if(font.registeredFont)return;
        state.putDictionary(font,"FID",new FontId());
        if(state.undoLog.active()&&!state.globalObject(font))state.undoLog.record(()->font.registeredFont=false);
        font.registeredFont=true;
    }
    Dictionary activeFont(){
        if(currentFont!=null)return currentFont;
        if(initialFont==null){
            initialFont=new Dictionary();
            initialFont.put("FontType",3d);
            initialFont.put("FontName",state.systemString(""));
            initialFont.put("PaintType",0d);
            initialFont.put("FontMatrix",List.of(1d,0d,0d,1d,0d,0d));
            initialFont.put("FontBBox",new Procedure(List.of(0d,0d,0d,0d)));
            initialFont.put("Encoding",state.encodings.standard);
            initialFont.put("BuildChar",new Procedure(List.of(Opcode.POP,Opcode.POP,0d,0d,Opcode.SETCHARWIDTH)));
            for(String key:List.of("FontMatrix","FontBBox","BuildChar"))state.readOnlyObjects.add(initialFont.get(key));
            finishBuiltInFont(initialFont);
        }
        return initialFont;
    }
    record FontSelection(Dictionary current,Dictionary root){}
    FontSelection selection(){return new FontSelection(currentFont,rootFont);}
    void restoreSelection(FontSelection saved){currentFont=saved.current();rootFont=saved.root();}
    void restoreSelection(FontSelection saved,List<FontSelection> stack){
        restoreSelection(saved);
        savedFonts.clear();
        savedFonts.addAll(stack);
    }
    final ArrayList<FontSelection> savedFonts=new ArrayList<>();
    Dictionary font(Object value) {
        if(!(value instanceof Dictionary d)||!d.containsKey("FontType")||!d.containsKey("FontMatrix")) throw error("invalidfont");
        return d;
    }
    static final Set<String> STANDARD_FONTS=Set.of(
        "Courier","Courier-Bold","Courier-Oblique","Courier-BoldOblique",
        "Helvetica","Helvetica-Bold","Helvetica-Oblique","Helvetica-BoldOblique",
        "Helvetica-Narrow","Helvetica-Narrow-Bold","Helvetica-Narrow-Oblique","Helvetica-Narrow-BoldOblique",
        "Times-Roman","Times-Bold","Times-Italic","Times-BoldItalic",
        "AvantGarde-Book","AvantGarde-BookOblique","AvantGarde-Demi","AvantGarde-DemiOblique",
        "Bookman-Light","Bookman-LightItalic","Bookman-Demi","Bookman-DemiItalic",
        "NewCenturySchlbk-Roman","NewCenturySchlbk-Bold","NewCenturySchlbk-Italic","NewCenturySchlbk-BoldItalic",
        "Palatino-Roman","Palatino-Bold","Palatino-Italic","Palatino-BoldItalic",
        "Symbol","ZapfDingbats","ZapfChancery-MediumItalic");
    final Map<Dictionary,String> hostFamilies=new IdentityHashMap<>();
    private final Map<String,Dictionary> hostSets=new HashMap<>();
    Dictionary standardFont(String name) {
        var result=state.allocated(new Dictionary());
        result.put("FontName",new Name(name));
        Object encoding=state.encodings.standard;
        if(name.equals("Symbol")){
            encoding=HostGlyphs.symbol();
            state.readOnlyObjects.add(encoding);
        }
        result.put("Encoding",encoding);
        var hostCharacters=hostSets.computeIfAbsent(name,family->{
            var glyphs=new Dictionary();
            if(languageLevel!=LanguageLevel.COMPATIBILITY)glyphs.put(".notdef",NullValue.INSTANCE);
            for(String glyph:HostGlyphs.names())glyphs.put(glyph,NullValue.INSTANCE);
            glyphs.readOnly=true;
            hostFamilies.put(glyphs,family);
            return glyphs;
        });
        result.put("CharStrings",hostCharacters);
        var bbox=state.allocated(new Procedure(HostGlyphs.bounds(name)));
        state.readOnlyObjects.add(bbox);
        result.put("FontBBox",bbox);
        result.put("FontType",1.0);
        var matrix=state.allocated(new PsArray(new Object[]{0.001,0.0,0.0,0.001,0.0,0.0}));
        state.readOnlyObjects.add(matrix);
        result.put("FontMatrix",matrix);
        finishBuiltInFont(result);
        registerFont(name,result,state.globalObject(result));
        return result;
    }
    // Aliases and their standard fonts share the same dictionary. Remember
    // only the last lookup per substitute face, and freeze its provenance
    // in each derived font. This preserves findfont identity and VM costs.
    private record Request(Dictionary font,String label) {}
    private Map<String,Request> substitutions;
    private final Set<String> usedAliases=new java.util.TreeSet<>();
    String aliases(){return String.join(", ",usedAliases);}
    String substitution(Dictionary source) {
        if (source.fontSubstitution != null) return source.fontSubstitution;
        if (substitutions == null || !(source.get("FontName") instanceof Name face)) return null;
        Request request = substitutions.get(face.text());
        return request != null && request.font() == source ? request.label() : null;
    }
    Dictionary findFont(Object key) {
        Object id=state.lookupKey(key);
        Object value=state.globalAllocation?globalFonts.get(id):fonts.getOrDefault(id,globalFonts.get(id));
        if(!(id instanceof String name))return font(value);
        if (substitutions != null) substitutions.remove(name);
        if(value==null&&name.endsWith("-ISOLatin1")){
            String family=name.substring(0,name.length()-"-ISOLatin1".length());
            if(STANDARD_FONTS.contains(family)){
                var copy=state.allocated(new Dictionary());
                copy.putAll(findFont(new Name(family)));
                copy.put("FontName",new Name(name));
                copy.put("Encoding",state.encodings.latin);
                finishBuiltInFont(copy);
                registerFont(name,copy,state.globalObject(copy));
                return copy;
            }
        }
        if(value==null){
            String substitute=switch(name){
                case "Times","GaramondNo8-Reg" -> "Times-Roman";
                case "CourierNewBold-Bold","LetterGothic-Bol" -> "Courier-Bold";
                case "Fixed" -> "Courier";
                case "dialog" -> "Helvetica";
                case "Century" -> "NewCenturySchlbk-Roman";
                default -> null;
            };
            if(substitute!=null) {
                var resolved = findFont(new Name(substitute));
                usedAliases.add(name+" -> "+substitute);
                if (state.graphics.auditing()) {
                    if (substitutions == null) substitutions = new HashMap<>();
                    substitutions.put(substitute, new Request(resolved, name+" -> "+substitute));
                }
                return resolved;
            }
        }
        if(value==null&&STANDARD_FONTS.contains(name)) return standardFont(name);
        if(value==null) throw error("invalidfont: "+name);
        return font(value);
    }
    private Dictionary fontOperand(Object value){
        if(!(value instanceof Dictionary candidate))throw error("typecheck");
        if(languageLevel!=LanguageLevel.COMPATIBILITY&&!candidate.registeredFont)
            throw error("invalidfont");
        state.readable(candidate);
        return font(candidate);
    }
    private static GraphicsModel.Matrix fontScaling(double scale){
        return new GraphicsModel.Matrix(scale,0,0,scale,0,0);
    }
    private Dictionary selectionSource(Object key,int depth){
        // PLRM §8.2: only a resource miss executes the name findfont.
        Object binding=state.lookup("findfont");
        if(binding==state.system.get("findfont")||languageLevel==LanguageLevel.COMPATIBILITY)return findFont(key);
        Object id=state.lookupKey(key);
        if(globalFonts.containsKey(id)||!state.globalAllocation&&fonts.containsKey(id))return findFont(key);
        state.push(key);
        state.command(Command.of("findfont"),depth+1);
        return fontOperand(state.pop());
    }
    static Object mappingVector(Dictionary font){
        // Mapping accumulates the parent matrices itself. Use the original
        // descendants so a propagated transformation is never applied twice.
        return (font.originalFont==null?font:font.originalFont).get("FDepVector");
    }
    private void recordDerivation(Dictionary source,Dictionary result,GraphicsModel.Matrix transform,
                                  GraphicsModel.Matrix combined,int depth){
        result.originalFont=source.originalFont==null?source:source.originalFont;
        result.fontScale=source.fontScale==null?transform:transform.concat(source.fontScale);
        result.put("OrigFont",result.originalFont);
        result.put("ScaleMatrix",fontArray(state.matrixComponents(result.fontScale)));
        if(!Double.valueOf(0).equals(source.get("FontType"))||!(mappingVector(source) instanceof List<?> vector))return;
        state.readable(vector);
        Object[] children=new Object[vector.size()];
        for(int i=0;i<children.length;i++){
            state.tick();
            Object child=vector.get(i);
            if(child instanceof Dictionary d&&Double.valueOf(0).equals(d.get("FontType")))
                child=transformedFont(d,combined,depth+1);
            children[i]=child;
        }
        result.put("FDepVector",fontArray(children));
    }
    Dictionary transformedFont(Dictionary source,GraphicsModel.Matrix transform) {
        return transformedFont(source,transform,0);
    }
    private Dictionary transformedFont(Dictionary source,GraphicsModel.Matrix transform,int depth){
        if(depth>=16)throw error("limitcheck: composite font depth");
        // The font acts first, then the requested transform (PLRM §8.2, makefont).
        var m=transform.concat(state.matrix(source.getOrDefault("FontMatrix",List.of(1d,0d,0d,1d,0d,0d))));
        // Derived font dictionaries always live in the source font's VM.
        boolean originalMode=state.globalAllocation;
        state.allocationMode(state.globalObject(source));
        try{
            var result=state.allocated(new Dictionary());
            if (state.graphics.auditing()) result.fontSubstitution = substitution(source);
            for(var entry:source.entrySet()) {state.tick();result.put(entry.getKey(),entry.getValue());}
            result.put("FontMatrix",fontArray(state.matrixComponents(m)));
            result.bitmapGlyph=source.bitmapGlyph;
            result.cffProgram=source.cffProgram;
            if(languageLevel!=LanguageLevel.COMPATIBILITY)recordDerivation(source,result,transform,m,depth);
            result.registeredFont=source.registeredFont;
            result.cidLeaf=source.cidLeaf;
            result.procedureCid=source.procedureCid;
            result.readOnly=true;
            return result;
        }finally{state.allocationMode(originalMode);}
    }
    PsArray fontArray(Object... cells){
        var array=state.allocated(new PsArray(cells));
        state.makeReadonly(array);
        return array;
    }
    int fontByte(Dictionary font,String name,int fallback){
        int value=integer(font.getOrDefault(name,(double)fallback));if(value<0||value>255)throw error("invalidfont");return value;
    }

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case FONTDIRECTORY -> state.push(state.globalAllocation?globalFonts:visibleFonts);
            case DEFINEFONT -> defineFont();
            case SCALEFONT, MAKEFONT -> {
                Object parameter=state.pop(),source=state.pop();
                var transform=opcode==Opcode.SCALEFONT?fontScaling(number(parameter)):state.matrix(parameter);
                state.push(transformedFont(fontOperand(source),transform));
            }
            case SETFONT -> {currentFont=fontOperand(state.pop());rootFont=null;}
            case CURRENTFONT -> state.push(activeFont());
            case FINDFONT -> state.push(findFont(state.pop()));
            case SELECTFONT -> {
                Object transform=state.pop();
                Dictionary source=selectionSource(state.pop(),depth);
                GraphicsModel.Matrix m;
                if(PsNumbers.numeric(transform)) m=fontScaling(number(transform));
                else m=state.matrix(transform);
                currentFont=transformedFont(source,m);rootFont=null;
            }
            case UNDEFINEFONT -> {
                Object name=state.lookupKey(state.pop());
                state.clearNativeFonts();
                if(state.globalAllocation)globalFonts.remove(name);
                state.mutations.remove(fonts,name);
            }
            case ROOTFONT -> state.push(rootFont==null?activeFont():rootFont);
            default -> throw new AssertionError(opcode);
        }
    }
}
