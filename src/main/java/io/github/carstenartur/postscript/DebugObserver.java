// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.DebugSession.*;
import static io.github.carstenartur.postscript.Interpreter.*;

/**
 * Read-only observations (PLRM §§3.4–3.8, 4.2, 5.2, 7.1).
 * Never evaluate PostScript, traverse children recursively or read a file.
 */
final class DebugObserver {
    private static final int EVENT_LIMIT=32, DEFINITIONS=2048;
    private static final Binding EMPTY=new Binding("","","",-1);
    private record Definition(int offset,int parent){}
    private final State vm;
    private final OperandTrace trace;
    private final Map<Integer,Map<String,Definition>> definitions=new HashMap<>();
    private final ArrayDeque<Event> events=new ArrayDeque<>();
    private int definitionCount, step=-1, offset=-1, beforeCount, depth, parent;
    private String op="",reason="";
    private OperandTrace.Snapshot before;
    private Watch watch=Watch.NONE;
    private boolean dropped;
    private View view;

    DebugObserver(State vm) {
        this.vm=vm;
        trace=vm.stack.track();
    }
    void configure(Request request) {
        watch=request.watch();
        depth=request.maxDepth();
        events.clear();
        reason="";
        dropped=false;
    }

    boolean restricted(Object raw) {
        var o=ExecutionOverride.data(raw);
        return vm.noAccessObjects.contains(o)||vm.executeOnlyObjects.contains(o);
    }
    private static String shortName(String text) {
        return text.length()>96?text.substring(0,96)+"…":text;
    }
    private String safe(Object raw) {
        return raw==null?"":restricted(raw)?"<restricted>":shortName(vm.describe(raw));
    }
    private String type(Object value) {
        try {return vm.typeName(value);}
        catch(IllegalArgumentException unknown){return "object";}
    }
    private String describe(Object value) {
        if(value instanceof List<?> list && !restricted(list)){
            StringBuilder out=new StringBuilder("[");
            for(int i=0;i<Math.min(5,list.size());i++){
                if(i!=0)out.append(' ');
                out.append(safe(list.get(i)));
            }
            if(list.size()>5)out.append(" …");
            return shortName(out.append(']').toString());
        }
        return safe(value);
    }
    private OperandTrace.Snapshot snapshot() {
        return trace.snapshot(this::type,this::describe,this::restricted);
    }
    private String scope(Dictionary d) {
        if(d==vm.system)return "systemdict";
        if(d==vm.user)return "userdict";
        if(d==vm.global)return "globaldict";
        int id=trace.objectId(d);
        return id==0?"dict":"dict #"+id;
    }
    private Dictionary find(String name) {
        for(int i=vm.dictionaries.size()-1;i>=0;i--){
            Dictionary d=vm.dictionaryAt(i);
            if(d.containsKey(name))return d;
        }
        return null;
    }
    private Binding binding(Object item) {
        if(item instanceof Opcode code)return new Binding(code.text,"bound",code.text,-1);
        if(!(item instanceof Command command))return EMPTY;
        String name=command.text();
        Dictionary d=find(name);
        if(d==null)return new Binding(shortName(name),"undefined","",-1);
        if(restricted(d))return new Binding(shortName(name),scope(d),"<restricted>",-1);
        Definition source=definition(d,name);
        return new Binding(shortName(name),scope(d),safe(d.get(name)),source==null?-1:source.offset());
    }
    private Definition definition(Dictionary d,String name) {
        Map<String,Definition> table=definitions.get(trace.objectId(d));
        return table==null?null:table.get(name);
    }

    boolean pause(int next,int calls) {
        if(next<vm.debug.resumeFrom)return false;
        if(depth>=0 && calls<=depth && reason.isEmpty())reason="Call depth";
        return !reason.isEmpty();
    }
    void begin(Object item,int index,int at) {
        step=index;
        offset=at;
        op=safe(item);
        beforeCount=vm.stack.size();
        before=snapshot();
        trace.begin(index,at);
        parent=trace.idAt(0);
        if(item instanceof Command command){
            String name=command.text();
            Dictionary d=find(name);
            if(d!=null && !restricted(d)){
                if(d!=vm.system || watch.access()==Access.READ || watch.access()==Access.ANY)read(d,name);
                Definition source=definition(d,name);
                if(source!=null && !(d.get(name) instanceof Procedure))trace.deriveFrom(source.parent());
            }
        }
    }

    private void event(String kind,String name,String scope,String old,String value,int id,boolean match) {
        if(step<0 || step+1<vm.debug.resumeFrom)return;
        if(events.size()==EVENT_LIMIT){events.removeFirst();dropped=true;}
        events.addLast(new Event(kind,shortName(name),scope,old,value,offset,step,id));
        if(match && reason.isEmpty())reason=kind+" "+shortName(watch.key());
    }
    private boolean watches(Access access,String name,int object) {
        if(watch.access()!=access && watch.access()!=Access.ANY)return false;
        return watch.key().equals("*") || watch.key().equals(name) || (object>0 && watch.key().equals("#"+object));
    }
    void read(Dictionary d,Object key) {
        if(restricted(d))return;
        String name=key instanceof String s?s:safe(key);
        int object=trace.objectId(d);
        event("read",name,scope(d),"",safe(d.get(key)),object,watches(Access.READ,name,object));
    }
    void write(Dictionary d,Object key,Object old,Object value) {
        if(restricted(d))return;
        String name=key instanceof String s?s:safe(key);
        int object=trace.objectId(d);
        if(object!=0 && key instanceof String && name.length()<=128){
            if(value==null){
                var entries=definitions.get(object);
                if(entries!=null && entries.remove(name)!=null)definitionCount--;
            }else if(definitionCount<DEFINITIONS || definition(d,name)!=null){
                var entries=definitions.computeIfAbsent(object,k->new HashMap<>());
                if(entries.put(name,new Definition(offset,parent))==null)definitionCount++;
            }else dropped=true;
        }
        Access access=value==null?Access.DELETE:Access.WRITE;
        event(value==null?"delete":"write",name,scope(d),safe(old),safe(value),object,
                watches(access,name,object)||mutationOfWatch(d));
    }
    private boolean mutationOfWatch(Object target) {
        if(watch.access()!=Access.MUTATE && watch.access()!=Access.ANY)return false;
        if(watch.key().equals("*"))return true;
        int storage=trace.storageId(target);
        if(storage==0)return false;
        if(watch.key().startsWith("#"))
            return watch.key().equals("#"+storage)||watch.key().equals("#"+trace.objectId(target));
        Object watched=vm.lookup(watch.key());
        return watched!=null && !restricted(watched) && storage==trace.storageId(watched);
    }
    void mutate(Object target,int index,Object old,Object value) {
        if(restricted(target))return;
        int storage=trace.storageId(target);
        event("mutate",Integer.toString(index),type(target),safe(old),safe(value),storage,mutationOfWatch(target));
    }
    void wroteBytes(PsString target,int index,int count) {
        if(count==0 || restricted(target))return;
        event("mutate",index+" + "+count,"stringtype","",safe(target),trace.storageId(target),
                mutationOfWatch(target));
    }
    void scope(String kind,Dictionary d) {
        if(restricted(d))return;
        String key=watch.key();
        boolean match=(watch.access()==Access.SCOPE || watch.access()==Access.ANY)
                && (key.equals("*")||d.containsKey(key));
        event(kind,match?key:"",scope(d),"","",trace.objectId(d),match);
    }
    void restored() {
        // Do not attribute a restored value to a definition from a discarded epoch.
        definitions.clear();
        definitionCount=0;
        event("restore","","VM","","",0,(watch.access()==Access.SCOPE || watch.access()==Access.ANY) && watch.key().equals("*"));
    }

    boolean finish(boolean done,String failure) {
        var after=snapshot();
        if(before==null)before=after;
        var g=vm.graphics;
        var font=vm.fontManager.currentFont;
        var fonts=new LinkedHashMap<String,String>();
        fonts.put("Glyph cache bytes",""+vm.glyphBudget.bytes);
        fonts.put("Glyphs",""+vm.glyphBudget.entries);
        if(font!=null && !restricted(font)){
            for(String key:List.of("FontName","FontType","Encoding","WMode","FontMatrix"))
                if(font.containsKey(key))fonts.put(key,describe(font.get(key)));
        }
        view=new View(step,offset,op,before,after,beforeCount,vm.stack.size(),
                List.copyOf(events),dropped,done?EMPTY:binding(vm.debug.instruction),reason,
                Map.of("Local VM",vm.allocatedUnits+" / "+vm.maxLocalVm,"Global VM",vm.globalUnits+" / "+vm.maxGlobalVm,
                       "Allocation",vm.globalAllocation?"global":"local","Save depth",""+vm.vmOperators.saveDepth(),
                       "Execution stack",""+vm.executionFrames.size(),"Operand limit",""+vm.stack.limit()),
                Map.of("Color space",g.space().name(),"Overprint",""+g.colors().overprint,
                       "Overprint mode",""+g.colors().overprintMode,"Clip",g.clip()==null?"default":"active",
                       "Segments",""+g.pathSize(),"Saved states",""+vm.fontManager.savedFonts.size(),
                       "Line cap",""+g.lineCap(),"Line join",""+g.lineJoin(),
                       "Pages emitted",""+g.emittedPages(),"Drawings",""+g.drawingCount()),fonts,
                Map.of("Root cursor",""+vm.debug.source.position(),"Object format",""+vm.objectFormat,
                       "Input",vm.input==null?"closed":vm.input==vm.debug.source?"program":"nested",
                       "Open filters",vm.streams.debugFilters()),
                failure==null?Map.of():Map.of("Message",shortName(failure),"Instruction",op,"Offset",""+offset));
        return !reason.isEmpty();
    }
    View view(){return view;}
}
