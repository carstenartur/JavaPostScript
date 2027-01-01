// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsStateOperators.GState;
import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.ExecutionOverride;
import io.github.carstenartur.postscript.Interpreter.Procedure;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Optional job-local observer of operand occurrences (PLRM §§3.3, 3.4, 3.6.1
 * and 8.2, especially copy, dup, exch, index, roll and getinterval).
 * The interpreter keeps operating on its normal unboxed stack. The observer
 * carries separate occurrence labels, so exchanging two equal numbers is visible.
 * No mutable language objects are exported to debugger clients.
 */
public final class OperandTrace {
    private static final int VISIBLE=16;
    private static final int WINDOW=4096, MAX_IDENTITIES=4096;
    private static final int MAX_STORAGE_UNITS=4*1024*1024;

    /**
     * An occurrence keeps its ID during permutations. A new copy has its own ID
     * and identifies the original in parents. For computed values parents are
     * the bounded, top-first inputs consumed so far in that instruction. These
     * are local dependencies, not a complete history of nested procedure calls.
     * Step is zero-based. A negative step or offset means unknown. Object and
     * storage IDs use a separate job-local namespace. Zero means no tracked ID.
     * Start and length describe a view in elements or bytes, or are both -1.
     */
    public record Entry(int id,int step,int offset,String type,String value,
                        int objectId,int storageId,int start,int length,List<Integer> parents) {
        public Entry { parents=List.copyOf(parents); }
    }

    /** Up to 16 topmost entries and 16 consumed IDs, in pop order. */
    public record Snapshot(List<Entry> entries,List<Integer> consumed,boolean truncated) {
        public Snapshot {
            entries=List.copyOf(entries);
            consumed=List.copyOf(consumed);
        }
    }

    private record Label(int id,int step,int offset,List<Integer> parents){}
    private static final Label UNKNOWN=new Label(0,-1,-1,List.of());
    private final OperandStack stack;
    private final IdentityHashMap<Object,Integer> identities=new IdentityHashMap<>();
    private final List<Integer> consumed=new ArrayList<>(VISIBLE);
    private Label[] slots=new Label[32];
    private int step=-1,offset=-1,sequence,definition,storageUnits;
    private boolean incomplete;

    OperandTrace(OperandStack stack){
        this.stack=stack;
        for(int i=Math.min(stack.size(),WINDOW)-1;i>=0;i--)
            assign(stack.size()-1-i,stack.inspect(i),List.of());
    }

    void begin(int step,int offset){
        this.step=step;
        this.offset=offset;
        consumed.clear();
        definition=0;
        incomplete=false;
    }

    // Supplied by the dictionary observer when a name loads a tracked value.
    void deriveFrom(int id){definition=id;}

    private Label at(int position){
        if(position<0||position<stack.size()-WINDOW)return UNKNOWN;
        Label label=slots[position%WINDOW];
        return label==null?UNKNOWN:label;
    }
    int idAt(int depth){
        return depth<0||depth>=stack.size()?0:at(stack.size()-1-depth).id();
    }

    private void assign(int position,Object reference,List<Integer> parents){
        if(position>=slots.length&&slots.length<WINDOW){
            int capacity=slots.length;
            while(position>=capacity&&capacity<WINDOW)capacity*=2;
            slots=Arrays.copyOf(slots,capacity);
        }
        // Allocate identity labels on push, so asking for intermediate snapshots
        // does not change the numbering in an otherwise identical replay.
        if(reference!=null)objectId(reference);
        slots[position%WINDOW]=new Label(sequence<Integer.MAX_VALUE?++sequence:0,step,offset,parents);
    }
    void pushed(Object reference){
        List<Integer> inputs=definition>0?List.of(definition):List.copyOf(consumed);
        assign(stack.size()-1,reference,inputs);
        definition=0;
    }
    void copied(int from){
        // Called before the destination is committed to the operand stack.
        int source=at(from).id();
        if(source==0)incomplete=true;
        assign(stack.size(),null,source==0?List.of():List.of(source));
    }
    void swapped(int a,int b){
        Label first=at(a),second=at(b);
        int start=stack.size()-WINDOW;
        if(a>=start)slots[a%WINDOW]=second;
        if(b>=start)slots[b%WINDOW]=first;
    }
    void removed(int position){
        int id=at(position).id();
        if(id!=0&&consumed.size()<VISIBLE)consumed.add(id);
        else incomplete=true;
        slots[position%WINDOW]=null;
    }
    void cleared(){
        int n=stack.size();
        for(int i=1;i<=Math.min(n,VISIBLE);i++)removed(n-i);
        if(n>VISIBLE)incomplete=true;
        Arrays.fill(slots,null);
    }

    // Reading binaryBody avoids materializing writable cells just for inspection.
    private static Object cells(Object value){
        if(value instanceof Procedure p&&p.binaryBody() instanceof PsArray a)return a;
        if(value instanceof PackedArray packed)return packed.cells();
        return value;
    }
    private static Object backing(Object value){
        return switch(cells(value)){
            case PsArray a -> a.storageIdentity();
            case PsString s -> s.storageIdentity();
            case GState state -> state.value();
            case FileView file -> file.source();
            default -> value;
        };
    }
    private static boolean composite(Object value){
        return value instanceof List<?>||value instanceof Procedure||value instanceof Dictionary
                ||value instanceof PsString||value instanceof String||value instanceof GState
                ||value instanceof FileView||value instanceof OutputFile||value instanceof Lexer.Cursor
                ||value instanceof DecodeFilter;
    }

    // Cap reference count and direct backing-store size independently. A one-byte
    // subview can otherwise pin an entire large string. Never recurse into a
    // potentially cyclic array or dictionary, or hash its contents.
    private int identity(Object key){
        Integer id=identities.get(key);
        if(id!=null)return id;
        long cost=switch(key){
            case byte[] bytes -> bytes.length;
            case Object[] objects -> 8L*objects.length;
            case String text -> 2L*text.length();
            case Procedure p -> 8L*p.binaryBody().size();
            case List<?> items -> 8L*items.size();
            case Dictionary d -> 32L*d.size();
            default -> 0;
        };
        if(identities.size()>=MAX_IDENTITIES||cost>MAX_STORAGE_UNITS-storageUnits){
            incomplete=true;
            return 0;
        }
        storageUnits+=(int)cost;
        int next=identities.size()+1;
        identities.put(key,next);
        return next;
    }
    int objectId(Object raw){
        Object value=ExecutionOverride.data(raw);
        if(!composite(value))return 0;
        Object storage=backing(value);
        if(storage!=value&&identity(storage)==0)return 0;
        return identity(value);
    }
    int storageId(Object raw){
        Object value=ExecutionOverride.data(raw);
        return composite(value)?identity(backing(value)):0;
    }

    Snapshot snapshot(Function<Object,String> type,Function<Object,String> describe,Predicate<Object> restricted){
        int count=Math.min(VISIBLE,stack.size());
        var entries=new ArrayList<Entry>(count);
        boolean clipped=stack.size()>count;
        for(int depth=0;depth<count;depth++){
            var label=at(stack.size()-1-depth);
            if(label.id()==0)clipped=true;
            Object value=ExecutionOverride.data(stack.inspect(depth));
            boolean hidden=restricted.test(value);
            Object view=hidden?null:cells(value);
            int start=-1,length=-1;
            if(view instanceof PsArray a){start=a.storageOffset();length=a.size();}
            else if(view instanceof PsString s){start=s.storageOffset();length=s.length();}
            int object=hidden?0:objectId(value);
            int storage=hidden?0:storageId(value);
            entries.add(new Entry(label.id(),label.step(),label.offset(),type.apply(value),
                    hidden?"<restricted>":describe.apply(value),object,storage,start,length,label.parents()));
        }
        return new Snapshot(entries,consumed,clipped||incomplete);
    }
}
