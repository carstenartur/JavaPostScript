package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Per-job resource directories, category dispatch and enumeration (PLRM §3.9). */
final class ResourceManager {
    private final State state;
    private final int limit;
    private final LanguageLevel languageLevel;
    private final ResourceCapabilities capabilities;

    ResourceManager(State state,int limit,ResourceCapabilities capabilities){
        this.state=state;
        this.limit=limit;
        this.languageLevel=capabilities.languageLevel();
        this.capabilities=capabilities;
    }

    private final Dictionary resources=new Dictionary(),globalResources=new Dictionary();
    private Dictionary category(String name,boolean create,boolean globalScope){
        if(name.equals("Font"))return globalScope?state.fontManager.globalFonts:state.fontManager.fonts;
        var registry=globalScope?globalResources:resources;
        Object old=registry.get(name);
        if(old instanceof Dictionary d)return d;
        if(!create)return null;
        var result=new Dictionary();
        if(globalScope){state.globalObjects.add(result);registry.put(name,result);}else state.mutations.put(registry,name,result);
        return result;
    }
    Procedure substitute(Procedure candidate){
        var local=state.globalAllocation?null:category("IdiomSet",false,false);
        var match=IdiomRecognition.find(state,candidate,local,null);
        if(match==null)match=IdiomRecognition.find(state,candidate,category("IdiomSet",false,true),local);
        return match==null?candidate:match;
    }
    Dictionary resourceCategory(String category,Object key){
        var local=state.globalAllocation?null:category(category,false,false);
        if(local!=null&&local.containsKey(key))return local;
        var shared=category(category,false,true);
        return shared!=null&&shared.containsKey(key)?shared:null;
    }
    String resourceName(Object value){return state.dictionaryKey(value);}
    boolean matchResource(String pattern,String key){
        // PostScript glob syntax: * and ?, with backslash escaping. Dynamic programming avoids regex backtracking.
        if((long)(pattern.length()+1)*(key.length()+1)>limit)throw error("limitcheck: resource pattern");
        boolean[] previous=new boolean[key.length()+1];previous[0]=true;
        for(int i=0;i<pattern.length();i++){
            char c=pattern.charAt(i);boolean escaped=c=='\\'&&i+1<pattern.length();if(escaped)c=pattern.charAt(++i);
            boolean[] next=new boolean[key.length()+1];
            next[0]=!escaped&&c=='*'&&previous[0];
            for(int j=1;j<=key.length();j++){state.tick();next[j]=!escaped&&c=='*'?(previous[j]||next[j-1]):previous[j-1]&&(!escaped&&c=='?'||c==key.charAt(j-1));}
            previous=next;
        }
        return previous[key.length()];
    }
    private void resourceLookup(Opcode op,String category,Object key){
        var types=capabilities.types(category);
        boolean supported;
        Object instance=key;
        if(types!=null){
            supported=key instanceof Double n&&PsNumbers.integerRange(n)&&types.contains(n.intValue());
        }else{
            if(!(key instanceof Name||key instanceof Command||key instanceof String||key instanceof PsString)){
                if(op==Opcode.FINDRESOURCE)throw error("undefinedresource");
                state.push(false);return;
            }
            String name=resourceName(key);
            supported=capabilities.named(category).contains(name);
            if(op==Opcode.FINDRESOURCE&&supported){
                if(category.equals("IODevice")){
                    var text=state.allocated(new PsString(name.length()));
                    state.writeText(text,0,name);
                    instance=text;
                }else instance=new Name(name);
            }
        }
        if(op==Opcode.FINDRESOURCE){
            if(!supported)throw error("undefinedresource");
            state.push(instance);
        }else if(supported){
            state.push(0d);state.push(0d);state.push(true);
        }else state.push(false);
    }
    // findfont may cache a dictionary for encoding/metadata inspection without a host face.
    private boolean usableFont(Object font){
        if(!(font instanceof Dictionary d))return true;
        String face=state.fontManager.hostFamilies.get(d.get("CharStrings"));
        return face==null||capabilities.named("Font").contains(face);
    }
    private boolean available(String category,Object key){
        var directory=resourceCategory(category,key);
        if(directory!=null)return !category.equals("Font")||usableFont(directory.get(key));
        return key instanceof String name&&capabilities.named(category).contains(name);
    }
    private void enumerateResources(String category,int depth){
        Object scratch=state.pop();
        var proc=state.controlProcedure();
        String pattern=state.textOperand(state.pop());
        if(!(scratch instanceof PsString str))throw error("typecheck");
        state.writable(str);
        var types=capabilities.types(category);
        if(types!=null){
            if(pattern.equals("*"))state.enumerate(depth,types.iterator(),type->{
                state.push((double)type);return proc;
            });
            return;
        }
        // Snapshot both directories before user code can mutate them.
        var names=new TreeSet<>(capabilities.named(category));
        var others=new LinkedHashSet<>();
        for(int scope=0;scope<(state.globalAllocation?1:2);scope++){
            var directory=category(category,false,scope==0);
            if(directory==null)continue;
            for(var entry:directory.entrySet()){
                Object key=entry.getKey();
                state.tick();
                if(category.equals("Font")&&!usableFont(entry.getValue()))continue;
                if(key instanceof String name)names.add(name);
                else if(pattern.equals("*"))others.add(key);
            }
        }
        var named=names.iterator();
        var other=others.iterator();
        state.cycle(depth,()->{
            while(named.hasNext()){
                String key=named.next();
                state.tick();
                if(!matchResource(pattern,key))continue;
                state.writable(str);
                state.writeText(str,0,key);
                state.push(state.prefix(str,key.length()));
                return proc;
            }
            if(!other.hasNext())return null;
            state.tick();
            state.push(state.keyObject(other.next()));
            return proc;
        });
    }

    private static final Map<Opcode,String> METHODS=Map.of(
            Opcode.DEFINERESOURCE,"DefineResource",Opcode.UNDEFINERESOURCE,"UndefineResource",
            Opcode.FINDRESOURCE,"FindResource",Opcode.RESOURCESTATUS,"ResourceStatus",
            Opcode.RESOURCEFORALL,"ResourceForAll");
    private static final Set<String> CATEGORIES=Set.copyOf(ResourceCapabilities.categories());
    private final Map<String,Dictionary> implementations=new HashMap<>();
    private Dictionary defaultRendering;

    private static String instanceType(String category){
        if(ResourceCapabilities.implicit(category))return null;
        return switch(category){
            case "Encoding","ColorSpace" -> "arraytype";
            case "HWOptions" -> "stringtype";
            case "Generic" -> null;
            default -> "dicttype";
        };
    }

    private Dictionary implementation(String name){
        return implementations.computeIfAbsent(name,key->{
            var dict=new Dictionary();
            dict.put("Category",new Name(key));
            String type=instanceType(key);
            if(type!=null)dict.put("InstanceType",new Name(type));
            METHODS.forEach((op,method)->dict.put(method,op));
            dict.readOnly=true;
            state.globalObjects.add(dict);
            return dict;
        });
    }

    private void registerCategory(Object key,Dictionary dict){
        if(!state.globalAllocation||!state.globalObject(dict))throw error("invalidaccess");
        if(!(key instanceof String name))throw error("typecheck");
        if(dict.containsKey("InstanceType")&&!(dict.get("InstanceType") instanceof Name))throw error("typecheck");
        for(var entry:METHODS.entrySet()){
            Object method=dict.get(entry.getValue());
            if(method==null)throw error("undefined");
            if(!(method instanceof Opcode))state.controlProcedure(method);
        }
        state.putDictionary(dict,"Category",new Name(name));
    }

    private Object restrict(Object ref){
        Object value=ExecutionOverride.data(ref);
        if(!state.isWritable(value))return ref;
        if(value instanceof Dictionary){
            state.makeReadonly(value);
            return ref;
        }
        Object alias=state.accessReference(value);
        state.makeReadonly(alias);
        return ref instanceof ExecutionOverride?new ExecutionOverride(alias):alias;
    }

    void install(String cat,Object key,Object instance){
        state.putDictionary(category(cat,true,state.globalAllocation),key,instance);
        if(state.globalAllocation)remove(cat,key,false);
    }

    private void remove(String cat,Object key,boolean global){
        var directory=category(cat,false,global);
        if(directory!=null&&directory.containsKey(key))state.removeDictionary(directory,key);
    }

    Dictionary defaultRendering(){
        if(defaultRendering==null){
            defaultRendering=new Dictionary();
            defaultRendering.put("ColorRenderingType",1d);
            // Legacy jobs copy the default and add only an adaptation matrix.
            // Adding a WhitePoint to such a copy would switch off the sRGB preview.
            if(languageLevel!=LanguageLevel.COMPATIBILITY){
                var pass=state.builtInProcedure(5d,1d,Opcode.ROLL,Opcode.POP,Opcode.POP,Opcode.POP,Opcode.POP);
                var transforms=new PsArray(new Object[]{pass,pass,pass});
                var white=new PsArray(new Object[]{.95047,1d,1.08883});
                for(var array:List.of(transforms,white)){
                    state.globalObjects.add(array);
                    state.makeReadonly(array);
                }
                defaultRendering.put("WhitePoint",white);
                defaultRendering.put("TransformPQR",transforms);
            }
            defaultRendering.readOnly=true;
            state.globalObjects.add(defaultRendering);
        }
        return defaultRendering;
    }

    private Object find(String cat,Object key){
        var directory=resourceCategory(cat,key);
        if(directory!=null)return directory.get(key);
        if(!(key instanceof String name)||!capabilities.named(cat).contains(name))throw error("undefinedresource");
        return switch(cat){
            case "Encoding" -> state.system.get(name);
            case "CMap" -> state.cmaps.cmapResource(name);
            case "Category" -> implementation(name);
            case "ColorRendering" -> defaultRendering();
            case "OutputDevice" -> state.pages.outputDevice();
            case "ProcSet" -> switch(name){
                case "Trapping" -> state.separations.trappingProcedures();
                case "ColorRendering" -> state.colors.intent.procedures();
                case "BitmapFontInit" -> state.cmaps.bitmapProcSet();
                case "FontSetInit" -> state.fontSets.procedureSet();
                case "CIDInit" -> state.cmaps.cidProcSet();
                default -> throw error("undefinedresource");
            };
            default -> throw error("undefinedresource");
        };
    }

    void findEncoding(int depth){
        dispatch(Opcode.FINDRESOURCE,"Encoding",depth);
    }

    void execute(Opcode opcode,int depth){
        Object category=state.pop();
        dispatch(opcode,NameOperands.literal(category).text(),depth);
    }

    private void dispatch(Opcode opcode,String cat,int depth){
        if(!languageLevel.category(cat))throw error("undefined");
        var registered=resourceCategory("Category",cat);
        Dictionary custom=registered==null?null:(Dictionary)ExecutionOverride.data(registered.get(cat));
        if(custom==null&&languageLevel!=LanguageLevel.COMPATIBILITY&&!CATEGORIES.contains(cat))
            throw error("undefined");
        if(opcode==Opcode.DEFINERESOURCE){
            state.stack.inspect(1);
            String expected=custom!=null?(custom.get("InstanceType") instanceof Name n?n.text():null)
                    :languageLevel==LanguageLevel.COMPATIBILITY&&!cat.equals("Category")?null:instanceType(cat);
            if(expected!=null&&!expected.equals(state.typeName(ExecutionOverride.data(state.stack.peek()))))
                throw error("typecheck");
        }
        if(custom!=null){
            Object method=custom.get(METHODS.get(opcode));
            if(method!=opcode){
                int size=state.dictionaries.size();
                state.enter(custom);
                try{state.tick();state.executeValue(method,depth);}
                finally{while(state.dictionaries.size()>size)state.leave();}
                if(opcode==Opcode.DEFINERESOURCE)state.push(restrict(state.popReference()));
                return;
            }
        }
        if(opcode==Opcode.RESOURCEFORALL){enumerateResources(cat,depth);return;}
        if(ResourceCapabilities.implicit(cat)){
            if(opcode==Opcode.DEFINERESOURCE||opcode==Opcode.UNDEFINERESOURCE)throw error("invalidaccess");
            resourceLookup(opcode,cat,state.pop());
            return;
        }
        if(cat.equals("Font")&&opcode!=Opcode.RESOURCESTATUS){
            if(opcode==Opcode.FINDRESOURCE){
                Object key=state.lookupKey(state.stack.peek());
                if(!available(cat,key)&&(resourceCategory(cat,key)!=null||
                        key instanceof String name&&FontManager.STANDARD_FONTS.contains(name)))
                    throw error("undefinedresource");
            }
            state.fontManager.execute(switch(opcode){
                case DEFINERESOURCE -> Opcode.DEFINEFONT;
                case UNDEFINERESOURCE -> Opcode.UNDEFINEFONT;
                case FINDRESOURCE -> Opcode.FINDFONT;
                default -> throw new AssertionError(opcode);
            },depth);
            return;
        }
        Object ref=opcode==Opcode.DEFINERESOURCE?state.popReference():null;
        Object key=state.lookupKey(state.popReference());
        switch(opcode){
            case DEFINERESOURCE -> {
                if(state.globalAllocation)state.checkEntry(category(cat,true,true),key,ref);
                Object value=ExecutionOverride.data(ref);
                if(cat.equals("Category"))registerCategory(key,(Dictionary)value);
                if(cat.equals("CIDFont"))state.cmaps.prepareResource(value);
                Object instance=restrict(ref);
                install(cat,key,instance);
                state.push(instance);
            }
            case FINDRESOURCE -> state.push(find(cat,key));
            case RESOURCESTATUS -> {
                if(available(cat,key)){
                    state.push(0d);state.push(-1d);state.push(true);
                }else state.push(false);
            }
            case UNDEFINERESOURCE -> {
                remove(cat,key,false);
                if(state.globalAllocation)remove(cat,key,true);
            }
            default -> throw new AssertionError(opcode);
        }
    }
}
