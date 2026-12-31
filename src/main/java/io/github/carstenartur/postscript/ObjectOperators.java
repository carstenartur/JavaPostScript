package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** User object table, binary name indices and object formats for one job. */
final class ObjectOperators {
    private final State state;
    private final Interpreter outer;

    ObjectOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    private final Dictionary binaryNames=new Dictionary();
    private String userBinaryName(int index){
        Object name=binaryNames.get(Integer.toString(index));
        if(!(name instanceof Name n))throw error("undefined: binary user name");
        return n.text();
    }
    Object binaryValue(String bytes){
        if(state.objectFormat==0)throw BinaryTokens.syntax();
        int type=bytes.charAt(0);
        return switch(type){
            case 128,129,130,131 -> decodeSequence(bytes);
            case 132,133 -> (double)BinaryTokens.intAt(bytes,1,4,type==133);
            case 134,135 -> (double)(short)BinaryTokens.intAt(bytes,1,2,type==135);
            case 136 -> (double)(byte)bytes.charAt(1);
            case 137 -> BinaryTokens.number(bytes,2,bytes.charAt(1),false);
            case 138,139,140 -> finite(Float.intBitsToFloat(BinaryTokens.intAt(bytes,1,4,type==139||type==140)));
            case 141 -> {int b=bytes.charAt(1);if(b>1)throw BinaryTokens.syntax();yield b!=0;}
            case 142,143,144 -> state.materializeObject(new LiteralString(bytes.substring(type==142?2:3)),0);
            case 145,146,147,148 -> {String name=type<147?BinaryTokens.name(bytes.charAt(1)):userBinaryName(bytes.charAt(1));yield type==145||type==147?new Name(name):Command.of(name);}
            case 149 -> {
                int rep=bytes.charAt(1),width=BinaryTokens.width(rep,true),n=BinaryTokens.intAt(bytes,2,2,(rep&128)!=0);
                if(n>outer.limit||n>state.remaining)throw error("limitcheck: binary number array");
                var a=new Object[n];for(int j=0;j<n;j++){state.tick();a[j]=BinaryTokens.number(bytes,4+j*width,rep,true);}yield state.allocated(new PsArray(a));
            }
            default -> throw BinaryTokens.syntax();
        };
    }
    private Procedure decodeSequence(String bytes){
        return new BinaryObjectReader(bytes,outer.limit,state.remaining,new BinaryObjectReader.Runtime(){
            @Override public void tick(){state.tick();}
            @Override public int remaining(){return state.remaining;}
            @Override public String userBinaryName(int index){return ObjectOperators.this.userBinaryName(index);}
            @Override public Object lookup(String key){return state.lookup(key);}
            @Override public PsString stringAccess(PsString value,boolean exec){return state.stringAccess(value,exec);}
            @Override public PsString view(PsString value,int start,int n){return state.stringView(value,start,n);}
            @Override public <T> T allocate(T value){return state.allocated(value);}
            @Override public void complete(Procedure p,List<Object> body){
                p.replaceBody(body);state.allocated(p);state.runtimeProcedures.put(p,p);
            }
        }).decode();
    }
    void runBinary(BinaryLiteral literal,int depth){
        Object value;
        try{
            value=binaryValue(literal.bytes());
        }catch(SystemNames.Unassigned missing){
            state.errors.unassigned(missing,depth);
            return;
        }
        if(literal.execute()&&(value instanceof Procedure||value instanceof Command))state.executeValue(value,depth);
        else state.literal(value,depth);
    }
    void outputObject(OutputFile file,Object value,int tag){
        byte[] bytes=BinaryObjectWriter.encode(value,tag,state.objectFormat,outer.maxSourceChars,
                state::tick,state::readable,state.executableStrings,outer.languageLevel()!=LanguageLevel.COMPATIBILITY);
        if(file==null)file=state.streams.stdout();
        for(byte b:bytes){state.tick();file.write(b&255);}
    }

    private void userObject(Opcode opcode,int depth){
        boolean define=opcode==Opcode.DEFINEUSEROBJECT;
        Object value=define?state.popReference():NullValue.INSTANCE;
        int index=integer(state.pop());
        Object table=state.user.get("UserObjects");
        if(table==null&&!define)throw error("undefined");
        if(index<0||index>=outer.limit)throw error("rangecheck");
        List<?> cells=table==null?List.of():arrayItems(table);
        if(table!=null)state.readable(table);
        if(index>=cells.size()){
            if(!define)throw error("rangecheck");
            // PLRM §3.7.6. A replacement table is always local, even
            // when the caller has selected global allocation.
            int capacity=(int)Math.min(outer.limit,((index+10L)/10)*10);
            if(capacity>state.remaining)throw error("execution limit");
            state.remaining-=capacity;
            Object[] items=new Object[capacity];
            Arrays.fill(items,NullValue.INSTANCE);
            for(int i=0;i<cells.size();i++)items[i]=cells.get(i);
            items[index]=value;
            state.putDictionary(state.user,"UserObjects",state.allocatedLocal(new PsArray(items)));
        }else if(opcode==Opcode.EXECUSEROBJECT){
            state.executeValue(cells.get(index),depth);
        }else if(table instanceof Procedure proc){
            state.writable(proc);
            state.writeProcedure(proc,index,value);
        }else state.setArray(cells,index,value);
    }

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case CURRENTOBJECTFORMAT -> state.push((double)state.objectFormat);
            case SETOBJECTFORMAT -> state.objectFormat=state.parameterInt(state.pop(),0,4);
            case DEFINEUSERNAME -> {
                Object name=state.pop();int index=state.parameterInt(state.pop(),0,65535);
                if(!(name instanceof Name n))throw error("typecheck");
                state.mutations.put(binaryNames,Integer.toString(index),n);
            }
            case DEFINEUSEROBJECT, EXECUSEROBJECT, UNDEFINEUSEROBJECT -> userObject(opcode,depth);
            case PRINTOBJECT, WRITEOBJECT -> {
                int tag=integer(state.pop());
                Object value=state.popReference();
                outputObject(opcode==Opcode.PRINTOBJECT?null:state.streams.outputFile(state.pop()),value,tag);
            }
            default -> throw new AssertionError(opcode);
        }
    }
}
