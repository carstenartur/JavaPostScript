package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import io.github.carstenartur.postscript.Interpreter.State.CompositeChar;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** CMap construction, composition, CID lookup and font data loading for one job. */
final class CMapOperators {
    private final State state;
    private final int limit,dataLimit,imageLimit;
    private final LanguageLevel level;

    CMapOperators(State state,int limit,int dataLimit,int imageLimit,LanguageLevel level){
        this.state=state;
        this.limit=limit;
        this.dataLimit=dataLimit;
        this.imageLimit=imageLimit;
        this.level=level;
    }

    // Type 4 CIDFont bitmaps live in the font cache. VM restore discards
    // a font created since save, but leaves edits to older cache entries intact.
    final BitmapFontCache bitmapCache=new BitmapFontCache();
    private Dictionary bitmapInit;
    Dictionary bitmapProcSet(){
        if(bitmapInit==null){
            bitmapInit=new Dictionary();
            for(var op:Opcode.values())if(op.bitmapOperator())bitmapInit.put(op.text,op);
            bitmapInit.readOnly=true;
            state.globalObjects.add(bitmapInit);
        }
        return bitmapInit;
    }
    void prepareResource(Object value){
        if(!(value instanceof Dictionary font))throw error("typecheck");
        state.readable(font);
        if(state.globalAllocation&&!state.globalObject(font))throw error("invalidaccess");
        int kind=integer(font.get("CIDFontType"));
        if(level!=LanguageLevel.COMPATIBILITY&&(kind==1||kind==4)){
            state.fontManager.prepareFont(font);
            state.makeReadonly(font);
        }else if(kind==4){
            if(!font.containsKey("FontMatrix"))throw error("invalidfont");
            state.matrix(font.get("FontMatrix"));
            defineBitmapFont(font);
        }
    }

    void defineBitmapFont(Dictionary font){
        if(font.definedBitmapFont)return;
        if(state.undoLog.active()&&!state.globalObject(font))state.undoLog.record(()->{
            bitmapCache.discard(font);
            font.definedBitmapFont=false;
        });
        state.makeReadonly(font);
        font.definedBitmapFont=true;
    }
    void bitmapOperator(Opcode op){
        if(!(state.pop() instanceof Dictionary font))throw error("typecheck");
        state.readable(font);
        if(!font.definedBitmapFont)throw error("invalidfont");
        if(op==Opcode.ADDGLYPH){
            int cid=state.parameterInt(state.pop(),0,65535);
            String source=state.textOperand(state.pop());
            if(!(state.pop() instanceof List<?> values))throw error("typecheck");
            if(values.size()!=6&&values.size()!=10)throw error("rangecheck");
            double[] metrics=state.numberArray(values,values.size());
            bitmapCache.add(font,cid,metrics,source,state.fontCache.upper(),state.fontCache.size(),imageLimit,state::tick);
        }else{
            int last=op==Opcode.REMOVEALL?65535:state.parameterInt(state.pop(),0,65535);
            int first=op==Opcode.REMOVEALL?0:state.parameterInt(state.pop(),0,last);
            bitmapCache.remove(font,first,last,state::tick);
        }
        // Only ordinary glyphs are evictable under cache pressure.
        state.clearNativeFonts();
    }
    private CompositeChar bitmapChar(Dictionary parent,Dictionary cid,int index,int end){
        var glyph=bitmapCache.get(cid,index);
        if(glyph==null)throw error("invalidfont: missing bitmap CID 0");
        var leaf=new Dictionary();
        leaf.put("FontType",32d);
        leaf.put("WMode",parent.getOrDefault("WMode",0d));
        leaf.bitmapGlyph=glyph;
        leaf.cidLeaf=true;
        finishCidFont(leaf,cidMatrix(parent,cid));
        return new CompositeChar(leaf,"A",index,end);
    }
    private Dictionary cidInit;
    Dictionary cidProcSet(){
        if(cidInit==null){
            cidInit=new Dictionary();
            for(var op:Opcode.values())if(op.cidOperator())cidInit.put(op.text,op);
            cidInit.readOnly=true;
            state.globalObjects.add(cidInit);
        }
        return cidInit;
    }
    record CMapData(List<CMapIndex.Range> spaces,List<CMapIndex.Range> ranges,Map<Integer,GraphicsModel.Matrix> transforms){
        CMapData(List<CMapIndex.Range> spaces,List<CMapIndex.Range> ranges){this(spaces,ranges,Map.of());}
    }
    // Adobe Technical Note 5014 §§6–7. A rearrangement has a private CMap.
    // Its first component supplies a codespace and all the untouched glyphs.
    private record Rearrangement(Name key,List<Dictionary> children,CMapIndex template){}
    private Rearrangement rearrangement;
    private int pendingMatrix=-1;
    void saveCmapState(){
        var dictionary=cmapDictionary;
        var recipe=rearrangement;
        var kind=cmapOpcode;
        int index=cmapFontIndex,count=cmapCount,pending=pendingMatrix;
        state.undoLog.record(()->{
            cmapDictionary=dictionary;rearrangement=recipe;cmapOpcode=kind;
            cmapFontIndex=index;cmapCount=count;pendingMatrix=pending;
        });
    }
    private void beginRearrangedFont(){
        if(cmapDictionary!=null)throw error("syntaxerror");
        Object fontsList=state.pop(),key=state.pop();
        if(!(key instanceof Name name)||!(fontsList instanceof List<?> names))throw error("typecheck");
        state.readable(names);
        if(names.size()<2||names.size()>256)throw error("rangecheck");
        var children=new ArrayList<Dictionary>();
        for(Object entry:names){
            state.tick();
            if(!(entry instanceof Name component))throw error("typecheck");
            var font=state.fontManager.findFont(component);
            state.readable(font);
            if(state.globalAllocation&&!state.globalObject(font))throw error("invalidaccess");
            children.add(font);
        }
        var first=children.getFirst();
        CMapIndex template=null;
        List<CMapIndex.Range> spaces;
        if(integer(first.get("FontType"))==0){
            if(!(first.get("__CMapData") instanceof CMapIndex index))throw error("invalidfont: template CMap");
            template=index;
            spaces=index.spaces();
        }else spaces=List.of(new CMapIndex.Range(1,0,255,-1,0,false));
        if(spaces.size()>5000)throw error("limitcheck: template CMap");
        var defaults=new ArrayList<CMapIndex.Range>();
        for(var space:spaces){
            state.tick();
            var selector=new CMapIndex.Base(space.first(),space.length(),null);
            defaults.add(new CMapIndex.Range(space.length(),space.first(),space.last(),-1,0,false,selector));
        }
        var local=state.allocated(new Dictionary());
        local.put("CMapType",1d);
        local.put("CMapName",name);
        local.put("WMode",first.getOrDefault("WMode",0d));
        local.put("__CMapData",new CMapData(spaces,List.copyOf(defaults)));
        cmapDictionary=local;
        rearrangement=new Rearrangement(name,List.copyOf(children),template);
        cmapFontIndex=-1;
    }
    private void endRearrangedFont(){
        if(rearrangement==null||pendingMatrix>=0||cmapCount>=0)throw error("syntaxerror");
        composedFont(rearrangement.key(),cmapDictionary,rearrangement.children());
        state.makeReadonly(cmapDictionary);
        cmapDictionary=null;
        rearrangement=null;
    }
    private int cmapComponent(boolean matrix){
        if(cmapDictionary==null||cmapCount>=0||pendingMatrix>=0)throw error("syntaxerror");
        if(rearrangement==null)return state.parameterInt(state.pop(),0,255);
        return state.parameterInt(state.pop(),matrix?1:0,rearrangement.children().size()-1);
    }
    private void endUseMatrix(){
        if(pendingMatrix<0)throw error("syntaxerror");
        Object value=state.pop();
        state.readable(value);
        var transform=state.matrix(value);
        var data=cmapData(cmapDictionary);
        var transforms=new HashMap<>(data.transforms());
        transforms.put(pendingMatrix,transform);
        state.putDictionary(cmapDictionary,"__CMapData",new CMapData(data.spaces(),data.ranges(),Map.copyOf(transforms)));
        pendingMatrix=-1;
    }
    int cmapFontIndex;
    int cmapCount=-1;
    Dictionary cmapDictionary;
    Opcode cmapOpcode;
    CMapIndex.Range cmapRange(Object first,Object last,int cid,boolean notdef){
        String a=state.textOperand(first),b=state.textOperand(last);
        if(a.isEmpty()||a.length()>4||a.length()!=b.length())throw error("rangecheck: CMap code length");
        long x=cmapNumber(a,0,a.length()),y=cmapNumber(b,0,b.length());
        if(y<x||cid>65535||cid>=0&&!notdef&&y-x>65535-cid)throw error("rangecheck: CMap range");
        return new CMapIndex.Range(a.length(),x,y,cid,cmapFontIndex,notdef);
    }
    long cmapNumber(String text,int start,int length){long n=0;for(int j=0;j<length;j++)n=n*256+(text.charAt(start+j)&255);return n;}
    CMapData cmapData(Dictionary dictionary){
        return dictionary.get("__CMapData") instanceof CMapData data?data:new CMapData(List.of(),List.of());
    }
    void beginCmapRange(Opcode kind){
        if(pendingMatrix>=0)throw error("syntaxerror");
        if(rearrangement!=null&&(cmapFontIndex<0||kind!=Opcode.BEGINBFCHAR&&kind!=Opcode.BEGINBFRANGE))throw error("syntaxerror");
        if(cmapCount>=0||cmapDictionary==null)throw error("invalidaccess: CMap construction");
        cmapCount=state.size(state.pop());if(cmapCount>10000){cmapCount=-1;throw error("limitcheck: CMap ranges");}cmapOpcode=kind;
    }
    // PLRM §5.11.4. Store codes as intervals and copy individual names,
    // so later changes to the operand array cannot change the CMap.
    private void baseFontRange(Opcode kind,List<CMapIndex.Range> additions,int capacity){
        Object target=state.pop(),last=state.pop(),first=kind==Opcode.BEGINBFCHAR?last:state.pop();
        var range=cmapRange(first,last,-1,false);
        long count=range.last()-range.first()+1;
        if(rearrangement!=null){
            CMapIndex index=rearrangement.template();
            if(index==null?range.length()!=1:!index.covers(range.length(),range.first(),range.last(),state::tick))
                throw error("rangecheck: template codespace");
        }
        if(kind==Opcode.BEGINBFRANGE&&target instanceof List<?> names){
            state.readable(names);
            if(names.size()!=count)throw error("rangecheck: CMap name count");
            if(names.size()>capacity-additions.size())throw error("limitcheck: CMap ranges");
            // Source tuples are popped in reverse order, then reversed together.
            for(int j=names.size()-1;j>=0;j--){
                state.tick();
                if(!(names.get(j) instanceof Name name))throw error("typecheck");
                long code=range.first()+j;
                additions.add(new CMapIndex.Range(range.length(),code,code,-1,cmapFontIndex,false,new CMapIndex.Base(name)));
            }
            return;
        }
        if(additions.size()>=capacity)throw error("limitcheck: CMap ranges");
        CMapIndex.Base selector;
        if(kind==Opcode.BEGINBFCHAR&&target instanceof Name name)selector=new CMapIndex.Base(name);
        else{
            String text=state.textOperand(target);
            if(text.isEmpty()||text.length()>4)throw error("rangecheck: base font code");
            long code=cmapNumber(text,0,text.length());
            if(code+count>(1L<<(text.length()*8)))throw error("rangecheck: base font code");
            selector=new CMapIndex.Base(code,text.length(),null);
        }
        additions.add(new CMapIndex.Range(range.length(),range.first(),range.last(),-1,cmapFontIndex,false,selector));
    }
    void endCmapRange(Opcode kind){
        if(cmapCount<0||cmapDictionary==null||cmapOpcode!=kind)throw error("invalidaccess: CMap construction");
        var data=cmapData(cmapDictionary);var spaces=new ArrayList<>(data.spaces());var ranges=new ArrayList<>(data.ranges());
        if((long)spaces.size()+ranges.size()+cmapCount>10000)throw error("limitcheck: CMap ranges");
        var additions=new ArrayList<CMapIndex.Range>();
        for(int i=0;i<cmapCount;i++){
            state.tick();
            if(kind==Opcode.BEGINCODESPACERANGE){Object last=state.pop();additions.add(cmapRange(state.pop(),last,-1,false));}
            else if(kind==Opcode.BEGINBFCHAR||kind==Opcode.BEGINBFRANGE)baseFontRange(kind,additions,10000-spaces.size()-ranges.size());
            else{
                int cid=state.parameterInt(state.pop(),0,65535);
                Object last=state.pop();
                Object first=kind==Opcode.BEGINCIDCHAR||kind==Opcode.BEGINNOTDEFCHAR?last:state.pop();
                additions.add(cmapRange(first,last,cid,kind==Opcode.BEGINNOTDEFCHAR||kind==Opcode.BEGINNOTDEFRANGE));
            }
        }
        Collections.reverse(additions);if(kind==Opcode.BEGINCODESPACERANGE)spaces.addAll(additions);else ranges.addAll(additions);
        state.putDictionary(cmapDictionary,"__CMapData",new CMapData(List.copyOf(spaces),List.copyOf(ranges),data.transforms()));cmapCount=-1;cmapOpcode=null;
    }
    private final Map<String,Dictionary> identities=new HashMap<>();
    Dictionary cmapResource(String key){
        var category=state.resourceManager.resourceCategory("CMap",key);
        if(category!=null&&category.get(key) instanceof Dictionary cmap)return cmap;
        if(key.equals("Identity-H")||key.equals("Identity-V")){
            if(identities.containsKey(key))return identities.get(key);
            var cmap=new Dictionary();cmap.put("WMode",key.endsWith("V")?1d:0d);
            cmap.put("CMapName",new Name(key));cmap.put("CMapType",1d);
            cmap.put("__CMapData",new CMapData(List.of(new CMapIndex.Range(2,0,65535,-1,0,false)),List.of(new CMapIndex.Range(2,0,65535,0,0,false))));
            cmap.readOnly=true;
            state.globalObjects.add(cmap);
            identities.put(key,cmap);
            return cmap;
        }
        throw error("undefinedresource");
    }
    Dictionary composedFont(Object name,Object map,Object children){
        String key=state.resourceManager.resourceName(name);
        Dictionary cmap=map instanceof Dictionary d?d:cmapResource(state.resourceManager.resourceName(map));
        state.readable(cmap);
        if(state.globalAllocation&&!state.globalObject(cmap))throw error("invalidaccess");
        int mode=integer(cmap.getOrDefault("WMode",0d));if(mode<0||mode>1)throw error("invalidfont: WMode");
        var data=cmapData(cmap);if(data.spaces().isEmpty()||data.ranges().isEmpty())throw error("invalidfont: CMap ranges");
        if(!(children instanceof List<?> list))throw error("typecheck");
        if(list.isEmpty()||list.size()>256)throw error("invalidfont: CIDFont descendants");
        state.readable(list);
        for(int index:data.transforms().keySet())if(index>=list.size())throw error("rangecheck: CMap matrix index");
        var resolved=new ArrayList<Dictionary>();
        var encoding=new ArrayList<Double>();
        for(Object desc:list){
            state.tick();
            if(!(desc instanceof Dictionary)){
                String childKey=state.resourceManager.resourceName(desc);
                var cat=state.resourceManager.resourceCategory("CIDFont",childKey);
                if(cat==null)cat=state.resourceManager.resourceCategory("Font",childKey);
                if(cat!=null)desc=cat.get(childKey);
                else if(FontManager.STANDARD_FONTS.contains(childKey))desc=state.fontManager.standardFont(childKey);
                else throw error("undefinedresource");
            }
            if(!(desc instanceof Dictionary child))throw error("invalidfont");
            state.readable(child);
            if(state.globalAllocation&&!state.globalObject(child))throw error("invalidaccess");
            if(child.containsKey("CIDFontType")){
                int type=integer(child.get("CIDFontType"));
                if(type==1){
                    if(!(child.get("BuildGlyph") instanceof Procedure))throw error("invalidfont");
                }else if(type==4){
                    if(!child.definedBitmapFont)throw error("invalidfont: unregistered bitmap CIDFont");
                }else if(type==2&&!(child.get("sfnts") instanceof List<?>)||type!=0&&type!=2)throw error("unsupported: CIDFontType");
            }else{
                int type=integer(state.fontManager.font(child).get("FontType"));
                boolean nested=type==0&&switch(integer(child.get("FMapType"))){
                    case 2,4,5,6 -> true;
                    case 9 -> child.get("__CMapData") instanceof CMapIndex;
                    default -> false;
                };
                if(!nested&&type!=1&&type!=2&&type!=3&&type!=42)throw error("invalidfont: CMap base font");
            }
            var transform=data.transforms().get(resolved.size());
            encoding.add((double)resolved.size());
            resolved.add(transform==null?child:state.fontManager.transformedFont(child,transform));
        }
        for(var range:data.ranges()){
            state.tick();
            if(range.font()>=resolved.size())throw error("invalidfont: CMap font index");
            var child=resolved.get(range.font());
            var target=range.base();
            boolean proxy=level==LanguageLevel.LEVEL_3&&target==null&&!range.notdef()
                    &&Double.valueOf(3).equals(child.get("FontType"));
            if(!proxy&&(target==null)!=child.containsKey("CIDFontType"))throw error("invalidfont: CMap selector");
            if(target!=null){
                if(child.get("__CMapData") instanceof CMapIndex nested){
                    if(target.name()!=null||!nested.covers(target.width(),target.code(),target.code()+range.last()-range.first(),state::tick))
                        throw error("rangecheck: composite target");
                }else if(integer(child.get("FontType"))==0){
                    if(target.name()!=null)throw error("invalidfont: composite target");
                }else if(target.width()>1)throw error("rangecheck: base font code");
            }
        }
        var result=state.allocated(new Dictionary());result.put("FontType",0d);result.put("FontName",new Name(key));result.put("FMapType",9d);
        result.put("FontMatrix",state.fontManager.fontArray(1d,0d,0d,1d,0d,0d));
        result.put("FDepVector",state.fontManager.fontArray(resolved.toArray()));
        result.put("Encoding",state.fontManager.fontArray(encoding.toArray()));
        result.put("WMode",(double)mode);
        result.put("CMap",cmap);
        result.put("__CMapData",new CMapIndex(data.spaces(),data.ranges(),state::tick));
        state.fontManager.finishBuiltInFont(result);
        state.fontManager.registerFont(key,result,state.globalObject(result));
        return result;
    }
    private CompositeChar baseFontChar(Dictionary parent,Dictionary child,CMapIndex.Code code,int depth){
        var leaf=new Dictionary();
        for(var entry:child.entrySet()){state.tick();leaf.put(entry.getKey(),entry.getValue());}
        leaf.put("WMode",parent.getOrDefault("WMode",0d));
        finishCidFont(leaf,cidMatrix(parent,child));
        var target=code.base();
        if(integer(child.get("FontType"))==0){
            if(target==null||target.name()!=null)throw error("invalidfont: composite target");
            // Decode only the replacement bytes, never borrow from the outer show string.
            var nested=integer(leaf.get("FMapType"))==9
                    ?cmapChar(leaf,target.bytes(),0,depth+1)
                    :state.textOperators.compositeChar(leaf,target.bytes(),0,-1);
            if(nested.end()!=target.width())throw error("rangecheck: composite target");
            return new CompositeChar(nested.font(),nested.text(),nested.code(),code.end(),nested.glyph());
        }
        if(target==null||target.name()!=null){
            Name name=target==null?new Name(".notdef"):target.name();
            return new CompositeChar(leaf,"",-1,code.end(),name);
        }
        return new CompositeChar(leaf,target.bytes(),(int)target.code(),code.end());
    }
    // Type 0 incremental definitions use the live array or dictionary, so a
    // glyph added after composition is visible at the next lookup (§5.11.3).
    private Object directoryEntry(Dictionary font,int cid){
        Object directory=font.get("GlyphDirectory");
        state.readable(directory);
        if(directory instanceof Dictionary entries)return entries.get(state.lookupKey((double)cid));
        if(directory instanceof List<?> entries&&entries.size()>=integer(font.get("CIDCount"))){
            var value=entries.get(cid);
            return value==NullValue.INSTANCE?null:value;
        }
        throw error("invalidfont: GlyphDirectory");
    }

    private record GlyphSlice(int font,int first,int last){}
    private GlyphSlice slice(Dictionary font,String data,int index,int fd){
        int gd=integer(font.get("GDBytes")),base=integer(font.getOrDefault("CIDMapOffset",0d));
        if(fd<0||fd>4||gd<1||gd>4||base<0)throw error("invalidfont: CIDMap");
        int stride=fd+gd;
        long at=(long)base+(long)index*stride;
        if(at+2L*stride>data.length())throw error("invalidfont: CIDMap");
        int pos=(int)at;
        long id=cmapNumber(data,pos,fd),first=cmapNumber(data,pos+fd,gd),last=cmapNumber(data,pos+stride+fd,gd);
        if(last<first||last>data.length()||id>Integer.MAX_VALUE)throw error("invalidfont: CID glyph bounds");
        return new GlyphSlice((int)id,(int)first,(int)last);
    }

    boolean missingCid(Dictionary font,int cid){
        int type=integer(font.get("CIDFontType"));
        if(type==4)return bitmapCache.get(font,cid)==null;
        if(type==1)return false;
        int count=integer(font.get("CIDCount"));
        if(count<=0)throw error("invalidfont: CIDCount");
        if(cid>=count)return true;
        if(type!=0)return false;
        if(font.containsKey("GlyphDirectory"))return directoryEntry(font,cid)==null;
        var glyph=slice(font,state.textOperand(font.get("GlyphData")),cid,integer(font.get("FDBytes")));
        return glyph.first()==glyph.last();
    }
    CompositeChar cmapChar(Dictionary parent,String source,int start,int depth){
        if(depth>=16)throw error("limitcheck: nested CMap");
        if(!(parent.get("__CMapData") instanceof CMapIndex data)||!(FontManager.mappingVector(parent) instanceof List<?> descendants) )throw error("invalidfont");
        var code=data.decode(source,start,state::tick,level!=LanguageLevel.COMPATIBILITY);
        int index=code.cid();
        if(code.font()>=descendants.size()||!(descendants.get(code.font()) instanceof Dictionary cid))throw error("invalidfont");
        if(!cid.containsKey("CIDFontType")){
            if(code.base()==null&&Double.valueOf(3).equals(cid.get("FontType"))&&data.hasCid(source,start,code.end(),state::tick)){
                // PLRM p. 389. Type 3 proxy gets the final byte, and can forward
                // the original CID through a one-byte show inside its builder.
                int last=source.charAt(code.end()-1);
                var mapped=new CMapIndex.Code(-1,code.font(),code.end(),new CMapIndex.Base(last,1,null));
                var proxy=baseFontChar(parent,cid,mapped,depth);
                proxy.font().procedureCid=index;
                return proxy;
            }
            return baseFontChar(parent,cid,code,depth);
        }
        if(missingCid(cid,index)){
            var replacement=data.fallback(source,start,code.end(),state::tick);
            if(replacement.font()>=descendants.size()||!(descendants.get(replacement.font()) instanceof Dictionary substitute))
                throw error("invalidfont");
            cid=substitute;
            if(!cid.containsKey("CIDFontType"))return baseFontChar(parent,cid,replacement,depth);
            index=missingCid(cid,replacement.cid())?0:replacement.cid();
        }
        return cidCharacter(parent,cid,index,code.end());
    }
    CompositeChar cidCharacter(Dictionary parent,Dictionary cid,int index,int end){
        if(integer(cid.get("CIDFontType"))==1){
            var leaf=new Dictionary();
            for(var entry:cid.entrySet()){state.tick();leaf.put(entry.getKey(),entry.getValue());}
            leaf.put("FontType",10d);
            leaf.put("WMode",parent.getOrDefault("WMode",0d));
            leaf.procedureCid=index;
            leaf.cidLeaf=true;
            finishCidFont(leaf,cidMatrix(parent,cid));
            return new CompositeChar(leaf,"A",index,end);
        }
        if(integer(cid.get("CIDFontType"))==4)return bitmapChar(parent,cid,index,end);
        if(integer(cid.get("CIDFontType"))==0)return cidType0Char(parent,cid,index,end);
        Object mapping=cid.get("CIDMap");int glyph;
        if(mapping instanceof Double offset){long g=(long)index+integer(offset);if(g<0||g>Integer.MAX_VALUE)throw error("invalidfont");glyph=(int)g;}
        else{
            if(mapping==null)throw error("invalidfont: CIDMap");
            state.readable(mapping);
            if(mapping instanceof List<?> list&&!list.isEmpty()&&list.getFirst() instanceof Double){
                if(index>=list.size())throw error("invalidfont: CIDMap");
                glyph=integer(list.get(index));
            }else glyph=CidGlyphMap.lookup(mapping,index,integer(cid.get("GDBytes")),state::readable,state::tick);
        }
        if(glyph<0)throw error("invalidfont");
        var leaf=new Dictionary();leaf.putAll(cid);leaf.put("FontType",42d);leaf.put("__CIDGlyph",(double)glyph);leaf.put("WMode",parent.getOrDefault("WMode",0d));
        var m=cidMatrix(parent,cid);
        leaf.cidLeaf=true;
        finishCidFont(leaf,m);
        return new CompositeChar(leaf,"A",index,end);
    }
    private static void finishCidFont(Dictionary leaf,GraphicsModel.Matrix m){
        leaf.put("FontMatrix",List.of(m.a(),m.b(),m.c(),m.d(),m.e(),m.f()));
        leaf.registeredFont=true;
        leaf.readOnly=true;
    }
    private GraphicsModel.Matrix cidMatrix(Dictionary parent,Dictionary cid){
        var base=state.matrix(parent.get("FontMatrix"));
        return base.concat(state.matrix(cid.getOrDefault("FontMatrix",List.of(1d,0d,0d,1d,0d,0d))));
    }
    private Dictionary fontSetInit;
    Dictionary fontSetProcSet(){
        if(fontSetInit==null){
            fontSetInit=new Dictionary();
            fontSetInit.put("StartData",Opcode.FONTSET_STARTDATA);
            fontSetInit.readOnly=true;
            state.globalObjects.add(fontSetInit);
        }
        return fontSetInit;
    }

    // PLRM §§5.8.1 and 8.2. The resource key and the individual font names
    // are independent. Publish nothing until every face has been decoded.
    void startFontSetData(){
        Object count=state.pop();
        if(count instanceof Name){
            state.parameterInt(state.pop(),0,dataLimit);
            state.resourceManager.resourceName(state.pop());
            throw error("invalidfont: Chameleon font set");
        }
        int length=state.parameterInt(count,0,dataLimit);
        String key=state.resourceManager.resourceName(state.pop());
        if(state.input==null||state.currentDictionary()!=fontSetInit)
            throw error("invalidaccess: StartData needs streaming FontSetInit");
        var payload=state.allocated(new PsString(length));
        CidData.read(state.input,payload,"Binary",state::tick);
        byte[] data=new byte[length];
        payload.copyTo(0,data,0,length);
        var set=state.allocated(new Dictionary());
        state.makeReadonly(payload);
        set.put("GlyphData",payload);
        var members=new java.util.LinkedHashMap<String,Dictionary>();
        for(var program:CffOutline.fontSet(data,state::tick)){
            var face=program.face();
            var chars=state.allocated(new Dictionary(face.glyphs().size()));
            chars.cffProgram=program;
            for(int gid=0;gid<face.glyphs().size();gid++){
                state.tick();
                program.type2Glyph(gid,false,state::tick);
                chars.put(face.glyphs().get(gid),(double)gid);
            }
            chars.readOnly=true;
            var font=state.allocated(new Dictionary());
            font.put("FontType",2d);
            font.put("PaintType",0d);
            font.put("FontName",new Name(face.name()));
            font.put("CharStrings",chars);
            font.put("FontMatrix",state.allocated(new PsArray(face.matrix().toArray())));
            font.put("FontBBox",state.allocated(new PsArray(face.bbox().toArray())));
            font.put("Encoding",state.allocated(face.encoding()));
            for(String field:List.of("FontMatrix","FontBBox","Encoding"))state.makeReadonly(font.get(field));
            state.fontManager.finishBuiltInFont(font);
            members.put(face.name(),font);
        }
        set.readOnly=true;
        state.resourceManager.install("FontSet",key,set);
        for(var entry:members.entrySet()){
            state.fontManager.registerFont(entry.getKey(),entry.getValue(),state.globalAllocation);
        }
        state.clearNativeFonts();
        state.leave();
    }

    void startCidData(){
        int length=state.parameterInt(state.pop(),0,dataLimit);
        String format=state.textOperand(state.pop());
        int depth=state.dictionaries.size();
        if(state.input==null || depth<5 || state.dictionaryAt(depth-2)!=cidInit)
            throw error("invalidaccess: StartData needs streaming CIDInit");
        Dictionary instance=state.currentDictionary();
        if(integer(instance.get("CIDFontType"))!=0)throw error("invalidfont");
        String name=state.resourceManager.resourceName(instance.get("CIDFontName"));
        var payload=state.allocated(new PsString(length));
        CidData.read(state.input,payload,format,state::tick);
        // Register only once the entire declared payload has been validated.
        state.putDictionary(instance,"GlyphData",payload);
        state.resourceManager.install("CIDFont",name,instance);
        state.leave();
        state.leave();
    }
    Dictionary cidPrivate(Dictionary priv,String data){
        int count=state.parameterInt(priv.getOrDefault("SubrCount",0d),0,Math.min(65535,limit));
        if(count==0)return priv;
        int offset=state.parameterInt(priv.get("SubrMapOffset"),0,data.length());
        int width=state.parameterInt(priv.get("SDBytes"),1,4);
        var programs=CidData.subroutines(data,offset,width,count,state::tick);
        var local=new Dictionary();
        local.putAll(priv);
        local.put("Subrs",programs);
        return local;
    }
    CompositeChar cidType0Char(Dictionary parent,Dictionary cid,int index,int end){
        boolean vertical=integer(parent.getOrDefault("WMode",0d))==1;
        if(!(cid.get("FDArray") instanceof List<?> dictionaries)||dictionaries.isEmpty())throw error("invalidfont: FDArray");
        int fd=integer(cid.get("FDBytes"));
        if(fd<0||fd>4)throw error("invalidfont: FDBytes");
        String data=cid.containsKey("GlyphData")?state.textOperand(cid.get("GlyphData")):"";
        String program;
        long font;
        if(cid.containsKey("GlyphDirectory")){
            var entry=directoryEntry(cid,index);
            if(entry==null)throw error("invalidfont: missing CID 0");
            var bytes=state.textOperand(entry);
            if(bytes.length()<=fd)throw error("invalidfont: short glyph");
            font=cmapNumber(bytes,0,fd);
            program=bytes.substring(fd);
        }else{
            var glyph=slice(cid,data,index,fd);
            if(glyph.first()==glyph.last())throw error("invalidfont: missing CID 0");
            font=glyph.font();
            program=data.substring(glyph.first(),glyph.last());
        }
        state.readable(dictionaries);
        if(font>=dictionaries.size()||!(dictionaries.get((int)font) instanceof Dictionary definition))throw error("invalidfont: FD index");
        state.readable(definition);
        var chars=new Dictionary();chars.put("glyph",program);
        var leaf=new Dictionary();leaf.putAll(definition);if(definition.get("Private") instanceof Dictionary priv)leaf.put("Private",cidPrivate(priv,data));leaf.put("FontType",1d);leaf.put("FontName",new Name("CIDGlyph"));leaf.put("__VerticalCID",vertical);leaf.put("CharStrings",chars);leaf.put("Encoding",List.of(new Name("glyph")));
        var parentMatrix=cidMatrix(parent,cid);
        var m=parentMatrix.concat(state.matrix(definition.getOrDefault("FontMatrix",List.of(.001,0d,0d,.001,0d,0d))));
        leaf.cidLeaf=true;
        finishCidFont(leaf,m);
        return new CompositeChar(leaf,String.valueOf((char)0),index,end);
    }

    void execute(Opcode opcode){
        switch(opcode){
            case COMPOSEFONT -> {Object children=state.pop(),map=state.pop(),name=state.pop();state.push(composedFont(name,map,children));}
            case STARTDATA -> startCidData();
            case BEGINREARRANGEDFONT -> beginRearrangedFont();
            case ENDREARRANGEDFONT -> endRearrangedFont();
            case BEGINUSEMATRIX -> pendingMatrix=cmapComponent(true);
            case ENDUSEMATRIX -> endUseMatrix();
            case BEGINCMAP -> {if(cmapDictionary!=null)throw error("invalidaccess");cmapDictionary=state.currentDictionary();cmapFontIndex=0;}
            case ENDCMAP -> {
                if(rearrangement!=null||pendingMatrix>=0)throw error("syntaxerror");
                if(cmapDictionary==null||cmapCount>=0||state.currentDictionary()!=cmapDictionary)throw error("invalidaccess");
                cmapDictionary=null;
            }
            case USEFONT -> cmapFontIndex=cmapComponent(false);
            case USECMAP -> {
                if(rearrangement!=null||pendingMatrix>=0)throw error("syntaxerror");
                if(cmapDictionary==null||cmapCount>=0)throw error("invalidaccess");
                var inherited=cmapResource(state.resourceManager.resourceName(state.pop()));
                var local=cmapData(cmapDictionary);
                if(!local.spaces().isEmpty()||!local.ranges().isEmpty()||!local.transforms().isEmpty())throw error("invalidaccess: usecmap order");
                state.putDictionary(cmapDictionary,"__CMapData",cmapData(inherited));
            }
            case BEGINBFCHAR,BEGINBFRANGE,BEGINCIDCHAR,BEGINCIDRANGE,BEGINCODESPACERANGE,BEGINNOTDEFCHAR,BEGINNOTDEFRANGE -> beginCmapRange(opcode);
            case ENDBFCHAR -> endCmapRange(Opcode.BEGINBFCHAR);
            case ENDBFRANGE -> endCmapRange(Opcode.BEGINBFRANGE);
            case ENDCIDCHAR -> endCmapRange(Opcode.BEGINCIDCHAR);
            case ENDCIDRANGE -> endCmapRange(Opcode.BEGINCIDRANGE);
            case ENDNOTDEFCHAR -> endCmapRange(Opcode.BEGINNOTDEFCHAR);
            case ENDNOTDEFRANGE -> endCmapRange(Opcode.BEGINNOTDEFRANGE);
            case ENDCODESPACERANGE -> endCmapRange(Opcode.BEGINCODESPACERANGE);
            default -> throw new AssertionError(opcode);
        }
    }
}
