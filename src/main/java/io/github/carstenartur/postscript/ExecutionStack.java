package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.State;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import static io.github.carstenartur.postscript.Interpreter.error;

/** Active objects shared by execstack, $error and VM root validation (PLRM §§3.5, 3.7, 3.11). */
final class ExecutionStack {
    static final int HARD_DEPTH=128;
    private final State state;
    private final ArrayList<Object> frames=new ArrayList<>(16);
    private final BitSet pending=new BitSet();
    private boolean reportingOverflow;

    ExecutionStack(State state){this.state=state;}
    int size(){return frames.size();}
    List<Object> snapshot(){return List.copyOf(frames);}

    // A handler may need an emergency frame. Never relax the host recursion bound.
    boolean enter(Object object,int depth){
        if(depth>=HARD_DEPTH||size()>=HARD_DEPTH)throw error("execution nesting limit");
        if(size()>state.maxExecStack&&reportingOverflow){
            state.errors.nestedOverflow(object);
            return false;
        }
        if(size()>=state.maxExecStack&&!reportingOverflow){
            reportingOverflow=true;
            try{
                state.errors.dispatch("execstackoverflow",object,depth,null);
            }finally{reportingOverflow=false;}
            return false;
        }
        pending.set(size());
        frames.add(object);
        return true;
    }

    // The last call still has a debugger frame but its caller has no more cells to read.
    void tailPosition(){pending.clear(size()-1);}
    void leave(){
        frames.removeLast();
        pending.clear(size());
    }

    void validateRestore(long epoch,int restoredLimit){
        if(size()>restoredLimit)throw error("invalidrestore");
        for(int i=0;i<size();i++){
            state.tick();
            if(pending.get(i)&&state.lifetime.newerThan(epoch,frames.get(i)))throw error("invalidrestore");
        }
    }
}
