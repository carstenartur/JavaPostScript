package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.*;
import java.util.*;

/**
 * One binary sequence. Shells are registered before following references.
 *
 * PLRM §3.14.2, Fig. 3.3 and Table 3.27 describe the two header sizes and the type-dependent
 * meaning of each eight-byte record.
 */
final class BinaryObjectReader {
    interface Runtime {
        void tick();
        int remaining();
        String userBinaryName(int index);
        Object lookup(String key);
        PsString stringAccess(PsString original,boolean executable);
        PsString view(PsString source,int start,int length);
        <T> T allocate(T value);
        void complete(Procedure procedure,List<Object> body);
    }
    private final Runtime vm;
    private static IllegalArgumentException error(String message){return new IllegalArgumentException(message);}
    private static double finite(double value){
        if(!Double.isFinite(value))throw error("undefinedresult");
        return value;
    }
    private final int limit;
    private PsString storage;
    private PsArray cells;
    final String bytes;final boolean little;final int base,count;
    int recordEnd,stringStart;
    final Map<Integer,Object> decoded=new HashMap<>();
    final Set<Integer> visiting=new HashSet<>();
    final Map<Long,PsArray> arrays=new HashMap<>();
    final Map<Long,Procedure> procedures=new HashMap<>();
    final Map<Long,PsString> strings=new HashMap<>();
    BinaryObjectReader(String bytes,int limit,int initialBudget,Runtime vm){
        this.vm=vm;
        this.limit=limit;
        this.bytes=bytes;little=(bytes.charAt(0)&1)!=0;
        int shortCount=bytes.charAt(1);base=shortCount==0?8:4;
        count=shortCount==0?BinaryTokens.intAt(bytes,2,2,little):shortCount;
        if(count>limit||count>initialBudget||8L*count>bytes.length()-base)throw BinaryTokens.syntax();
        recordEnd=count*8;stringStart=bytes.length()-base;
    }
    // Bound the two shared stores independently before creating any VM aliases.
    // A long string must not allocate an equally long table of object references.
    private int firstString;
    // PLRM §3.14.2, pp. 166–167. Array offsets are relative to the first
    // top-level record. Both top-level and subsidiary records may be shared.
    private void checkArrayRange(int offset,int length){
        if(length!=0&&(offset<0||offset%8!=0||offset+8L*length>stringStart))throw BinaryTokens.syntax();
    }
    private void measure(int offset,int depth,BitSet seen){
        if(depth>=128)throw error("limitcheck: binary nesting");
        if(seen.get(offset/8))return;
        vm.tick();
        seen.set(offset/8);
        int at=base+offset,type=bytes.charAt(at)&127;
        int length=BinaryTokens.intAt(bytes,at+2,2,little);
        if(length==0)return;
        int value=BinaryTokens.intAt(bytes,at+4,4,little);
        if(type==5){
            checkRange(value,length);
            firstString=Math.min(firstString,value);
        }else if(type==9){
            checkArrayRange(value,length);
            recordEnd=Math.max(recordEnd,value+8*length);
            for(int j=0;j<length;j++){
                vm.tick();
                measure(value+8*j,depth+1,seen);
            }
        }
    }
    Procedure decode(){
        firstString=bytes.length()-base;
        var seen=new BitSet();
        for(int i=0;i<count;i++)measure(8*i,0,seen);
        // The procedure returned by token must see writes through overlapping arrays.
        cells=new PsArray(new Object[recordEnd/8]);
        var roots=cells.subList(0,count);
        for(int i=0;i<count;i++)roots.set(i,record(i*8,0));
        if(recordEnd>stringStart)throw BinaryTokens.syntax();
        var procedure=new Procedure(List.of());vm.complete(procedure,roots);return procedure;
    }
    String text(int offset,int length){
        if(length==0)return "";
        checkRange(offset,length);
        return bytes.substring(base+offset,base+offset+length);
    }
    private void checkRange(int offset,int length){
        if(offset<0||offset>bytes.length()-base-length)throw BinaryTokens.syntax();
        stringStart=Math.min(stringStart,offset);
        if(recordEnd>stringStart)throw BinaryTokens.syntax();
    }
    Object record(int offset,int depth){
        vm.tick();if(depth>=128)throw error("limitcheck: binary nesting");
        if(offset<0||offset%8!=0||offset>stringStart-8)throw BinaryTokens.syntax();
        Object cached=decoded.get(offset);if(cached!=null)return cached;
        if(!visiting.add(offset))throw error("limitcheck: cyclic binary array");
        recordEnd=Math.max(recordEnd,offset+8);
        int at=base+offset,raw=bytes.charAt(at),type=raw&127;
        boolean executable=(raw&128)!=0;
        // The second byte is a printobject tag. Allow a tag at top level for round trips.
        if(offset>=count*8&&bytes.charAt(at+1)!=0)throw BinaryTokens.syntax();
        int length=BinaryTokens.intAt(bytes,at+2,2,little),value=BinaryTokens.intAt(bytes,at+4,4,little);
        Object result=switch(type){
            case 0 -> {if(length!=0||value!=0)throw BinaryTokens.syntax();yield NullValue.INSTANCE;}
            case 1 -> {if(length!=0)throw BinaryTokens.syntax();yield (double)value;}
            case 2 -> {
                if(length>31)throw BinaryTokens.syntax();
                double n=finite(length==0?Float.intBitsToFloat(value):Math.scalb((double)value,-length));
                yield PsNumbers.integerRange(n)?new PsNumbers.WholeReal(n):n;
            }
            case 3,6 -> {
                String name=length==65535?BinaryTokens.name(value):length==0?vm.userBinaryName(value):length<32768?text(value,length):null;
                if(name==null)throw BinaryTokens.syntax();
                if(type==6){Object found=vm.lookup(name);if(found==null)throw error("undefined: "+name);yield found;}
                yield executable?Command.of(name):new Name(name);
            }
            case 4 -> {if(length!=0||value<0||value>1)throw BinaryTokens.syntax();yield value!=0;}
            case 5 -> {
                long key=((long)value<<16)|length;
                PsString str=strings.get(key);
                if(str==null){
                    if(length==0)yield vm.stringAccess(vm.allocate(new PsString(0)),executable);
                    checkRange(value,length);
                    if(storage==null){
                        storage=vm.allocate(new PsString(bytes.length()-base-firstString));
                        for(int i=0;i<storage.length();i++){vm.tick();storage.set(i,bytes.charAt(base+firstString+i)&255);}
                    }
                    str=vm.view(storage,value-firstString,length);
                    strings.put(key,str);
                }
                yield vm.stringAccess(str,executable);
            }
            case 9 -> {
                if(length>vm.remaining()||length>limit)throw error("limitcheck: binary array");
                checkArrayRange(value,length);
                long key=((long)value<<16)|length;
                if(!executable&&length>0&&arrays.containsKey(key))yield arrays.get(key);
                if(executable&&length>0&&procedures.containsKey(key))yield procedures.get(key);
                PsArray view=length==0?new PsArray(new Object[0]):cells.subList(value/8,value/8+length);
                if(executable){
                    var proc=new Procedure(List.of());
                    decoded.put(offset,proc);if(length>0)procedures.put(key,proc);
                    for(int j=0;j<length;j++)view.set(j,record(value+j*8,depth+1));
                    vm.complete(proc,view);
                    yield proc;
                }
                PsArray array=vm.allocate(view);
                decoded.put(offset,array);if(length>0)arrays.put(key,array);
                for(int j=0;j<length;j++)array.set(j,record(value+j*8,depth+1));
                yield array;
            }
            case 10 -> {if(length!=0||value!=0)throw BinaryTokens.syntax();yield Mark.ARRAY;}
            default -> throw BinaryTokens.syntax();
        };
        if(executable&&(type==0||type==1||type==2||type==4||type==10))result=new ExecutionOverride(result);
        visiting.remove(offset);decoded.put(offset,result);return result;
    }
}
