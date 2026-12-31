package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.*;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** Encodes record graphs independently of file handles and execution stacks. */
final class BinaryObjectWriter {
    private BinaryObjectWriter(){}
    static final class GraphLimit extends IllegalArgumentException {
        private static final long serialVersionUID=1L;
        GraphLimit(){super("limitcheck");}
    }
    private static IllegalArgumentException error(String message){return new IllegalArgumentException(message);}
    record BinaryRecord(int type,int tag,int length,int value){}
    private record Slice(int record,PsString value){}
    static byte[] encode(Object root,int tag,int objectFormat,int maxSourceChars, Runnable tick,java.util.function.Consumer<Object> readable,Set<PsString> executableStrings,boolean strict){
        if(objectFormat==0)throw error("undefined");
        if(tag<0||tag>255)throw error("rangecheck");
        if(strict)height(root,0,new IdentityHashMap<>(),tick,readable);
        boolean little=(objectFormat&1)==0;
        var objects=new ArrayList<Object>();objects.add(root);
        List<BinaryRecord> records=new ArrayList<>();var layout=new BinaryArrayLayout();var offsets=new IdentityHashMap<Object,Integer>();
        var strings=new java.io.ByteArrayOutputStream();
        var byStorage=new IdentityHashMap<Object,List<Slice>>();
        var groups=new ArrayList<List<Slice>>();
        var names=new java.util.HashMap<String,Integer>();
        for(int i=0;i<objects.size();i++){
            tick.run();
            Object ref=objects.get(i),value=ExecutionOverride.data(ref);
            readable.accept(value);
            int type,length=0,data=0;String bytes=null;List<?> array=null;
            switch(value){
                case NullValue ignored->type=0;
                case Double number->{if(Double.compare(number,Math.rint(number))==0&&number>=Integer.MIN_VALUE&&number<=Integer.MAX_VALUE){type=1;data=number.intValue();}
                    else{type=2;float n=number.floatValue();if(!Float.isFinite(n))throw error("rangecheck");data=Float.floatToIntBits(n);}}
                case PsNumbers.WholeReal real->{type=2;data=Float.floatToIntBits((float)real.value());}
                case Boolean b->{type=4;data=b?1:0;}
                case Name n->{type=3;bytes=n.text();}
                case Command c->{type=131;bytes=c.text();}
                case Opcode op->{type=6;bytes=op.text;}
                case String str->{type=5;bytes=str;}
                case PsString str->{
                    type=executableStrings.contains(str)?133:5;
                    length=str.length();
                    if(length>65535)throw error("limitcheck: binary string");
                    var group=byStorage.computeIfAbsent(str.storageIdentity(),k->{
                        var slices=new ArrayList<Slice>();groups.add(slices);return slices;
                    });
                    group.add(new Slice(i,str));
                }
                case List<?> list->{type=9;array=list;}
                case Procedure proc->{type=137;array=proc.binaryBody();}
                case Mark ignored->type=10;
                default->throw error("typecheck");
            }
            // PLRM §3.14.2. The high bit belongs to this occurrence.
            // Immediately evaluated names use the looked-up object's attributes.
            if(ref instanceof ExecutionOverride&&type!=6)type|=128;
            if(array!=null){
                length=array.size();Integer prior=offsets.get(value);
                if(prior!=null){records.add(new BinaryRecord(type,0,length,prior));continue;}
                if(length>65535||8L*(objects.size()+length)+strings.size()+4>maxSourceChars)throw error("limitcheck: binary object sequence");
                if(array instanceof PsArray view)layout.add(view,objects.size());
                else if(array instanceof PackedArray packed)layout.add(packed.cells(),objects.size());
                data=8*objects.size();offsets.put(value,data);objects.addAll(array);
            }
            if(bytes!=null&&(type==3||type==131||type==6)){
                int index=strict?-1:BinaryTokens.index(bytes);
                if(index>=0){data=index;length=65535;bytes=null;}
                else{
                    Integer offset=names.putIfAbsent(bytes,strings.size());
                    if(offset!=null){data=offset;length=bytes.length();bytes=null;}
                }
            }
            if(bytes!=null){
                length=bytes.length();
                if((type==3||type==131||type==6)&&(length==0||length>32767))throw error("rangecheck: binary name length");
                if(length>65535||8L*objects.size()+strings.size()+length+4>maxSourceChars)throw error("limitcheck: binary object sequence");
                data=strings.size();for(int j=0;j<length;j++){tick.run();strings.write(bytes.charAt(j)&255);}
            }
            records.add(new BinaryRecord(type,i==0?tag:0,length,data));
        }
        int base=records.size()*8;
        // Pack only referenced intervals. Adjacent and overlapping slices share bytes.
        for(var group:groups){
            group.sort(java.util.Comparator.comparingInt(slice->slice.value().storageOffset()));
            int start=0,end=-1,position=0;
            for(var slice:group){
                tick.run();
                var str=slice.value();int offset=str.storageOffset();
                if(offset>end){start=offset;end=offset;position=strings.size();}
                int extra=Math.max(0,offset+str.length()-end);
                if((long)base+strings.size()+extra+4>maxSourceChars)throw error("limitcheck: binary object sequence");
                for(int j=0;j<extra;j++){tick.run();strings.write(str.get(end-offset+j));}
                end+=extra;
                var old=records.get(slice.record());
                records.set(slice.record(),new BinaryRecord(old.type(),old.tag(),old.length(),position+(offset-start)));
            }
        }
        records=layout.pack(records,tick);
        base=records.size()*8;
        long fullSize=(long)base+strings.size()+4;boolean extended=fullSize>65535;
        if(extended)fullSize+=4;
        if(fullSize>maxSourceChars||fullSize>Integer.MAX_VALUE)throw error("limitcheck: binary object sequence");
        int total=(int)fullSize;
        var out=new java.io.ByteArrayOutputStream(total);out.write(127+objectFormat);
        if(extended){out.write(0);writeBinaryInt(out,1,2,little);writeBinaryInt(out,total,4,little);}
        else{out.write(1);writeBinaryInt(out,total,2,little);}
        for(var record:records){
            tick.run();out.write(record.type());out.write(record.tag());writeBinaryInt(out,record.length(),2,little);
            int kind=record.type()&127;writeBinaryInt(out,record.value()+(kind==5||(kind==3||kind==6)&&record.length()!=65535?base:0),4,little);
        }
        byte[] data=strings.toByteArray();out.write(data,0,data.length);return out.toByteArray();
    }
    // Strict structured output allows sharing but rejects cycles (PLRM §8.2).
    // Remember completed heights to bound work even for heavily shared graphs.
    private static int height(Object ref,int depth,IdentityHashMap<Object,Integer> heights,
                              Runnable tick,java.util.function.Consumer<Object> readable){
        tick.run();
        Object value=ExecutionOverride.data(ref);
        if(value instanceof Opcode||value instanceof PackedArray||value instanceof Procedure p&&p.isPacked())
            throw error("typecheck");
        if(!(value instanceof List<?>||value instanceof Procedure))return 0;
        readable.accept(value);
        Integer known=heights.get(value);
        if(depth>=128||known!=null&&(known<0||depth+known>128))throw new GraphLimit();
        if(known!=null)return known;
        heights.put(value,-1);
        int height=1;
        List<?> cells=value instanceof Procedure p?p.binaryBody():(List<?>)value;
        for(Object item:cells)height=Math.max(height,1+height(item,depth+1,heights,tick,readable));
        heights.put(value,height);
        return height;
    }

    static void writeBinaryInt(java.io.ByteArrayOutputStream out,int n,int count,boolean little){
        for(int i=0;i<count;i++)out.write(n>>>(8*(little?i:count-1-i))&255);
    }
}
