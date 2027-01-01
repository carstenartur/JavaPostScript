package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;

/**
 * Procedure binding and stack snapshots for one job.
 *
 * PLRM §3.12.1 covers operator substitution by bind. The stack-copy contracts are in §8.2
 * (dictstack and execstack).
 */
final class ExecutionOperators {
    private final State state;

    ExecutionOperators(State state){
        this.state=state;
    }

    private Procedure bind(Procedure p,int depth,Set<Procedure> seen){
        if(!state.isWritable(p)&&!p.isPacked())return p;
        if(seen!=null&&!seen.add(p))return p;
        if(depth>=128)throw error("execution nesting limit");
        // Resolve against live cells. Nested intervals can overlap the parent.
        for(int i=0;i<p.binaryBody().size();i++){
            state.tick();
            Object item=p.binaryBody().get(i);
            if(item instanceof Command c&&state.lookup(c.text()) instanceof Opcode op){
                state.writeProcedure(p,i,op);
            }else if(item instanceof Procedure nested){
                if(seen==null){
                    seen=Collections.newSetFromMap(new IdentityHashMap<>());
                    seen.add(p);
                }
                bind(nested,depth+1,seen);
                // Restrict only the reference embedded in this procedure.
                if(state.isWritable(nested)){
                    Procedure alias=state.executableView(nested,nested.sharedCells());
                    state.readOnlyObjects.add(alias);
                    state.writeProcedure(p,i,alias);
                }
            }
        }
        return p;
    }

    void copyDictionaryStack(Object target){
        copyStack(target,state.dictionaries);
    }

    private void copyStack(Object target,List<?> frames){
        int n=frames.size();
        if(!(target instanceof Procedure||target instanceof List<?>))throw error("typecheck");
        state.writable(target);
        int length=target instanceof Procedure p?p.binaryBody().size():((List<?>)target).size();
        if(length<n)throw error("rangecheck");
        // Reject a global destination before writing any cells.
        for(Object frame:frames)state.checkGlobalReference(target,frame);
        if(target instanceof Procedure proc){
            for(int i=0;i<n;i++){state.tick();state.writeProcedure(proc,i,frames.get(i));}
            state.push(n==length?proc:state.executableView(proc,proc.sharedCells().subList(0,n)));
        }else{
            var array=(List<?>)target;
            for(int i=0;i<n;i++){state.tick();state.setArray(array,i,frames.get(i));}
            state.push(n==length?array:state.arrayView(array,0,n));
        }
    }

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case COUNTEXECSTACK -> state.push((double)state.executionFrames.size());
            case EXECSTACK -> copyStack(state.pop(),state.executionFrames.snapshot());
            case BIND -> {
                Object item=state.pop();
                if(item instanceof List<?> list){
                    PsArray cells=arrayCells(list);
                    if(cells!=null)bind(state.executableView(list,cells),depth+1,null);
                    state.push(item);
                }
                else{
                    var bound=bind(procedure(item),depth+1,null);
                    state.push(state.idiomRecognition?state.resourceManager.substitute(bound):bound);
                }
            }
            default -> throw new AssertionError(opcode);
        }
    }
}
