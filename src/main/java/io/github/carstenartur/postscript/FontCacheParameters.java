package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Mark;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.integer;

/** PLRM §8.2 and Appendix C. Size is system-wide within a job. User thresholds participate in VM save. */
final class FontCacheParameters {
    private final int limit;
    private int size,lower,upper;

    FontCacheParameters(int limit){
        this.limit=limit;
        size=Math.min(1_000_000,limit);
        lower=Math.min(1_000,limit);
        upper=Math.min(10_000,limit);
    }

    int size(){return size;}
    int lower(){return lower;}
    int upper(){return upper;}

    void resize(int bytes){size=bytes;}

    void current(State state){
        state.push(Mark.ARRAY);
        state.push(size);
        state.push(lower);
        state.push(upper);
    }

    void thresholds(State state,int low,int high){
        lower=low;
        upper=high;
        // Changing admission policy must preserve existing cache entries.
        state.glyphBudget.upper=upper;
    }

    private int bounded(Object operand){
        return Math.min(limit,Math.max(0,integer(operand)));
    }

    void setLimit(State state){
        thresholds(state,lower,bounded(state.pop()));
    }

    void setParameters(State state,boolean allowResize){
        int count=state.stack.countToMark(Mark.ARRAY);
        int high=count>0?bounded(state.pop()):upper;
        int low=count>1?bounded(state.pop()):lower;
        int bytes=count>2?bounded(state.pop()):size;
        for(int i=3;i<count;i++){
            state.tick();
            state.pop();
        }
        state.pop();
        if(bytes!=size){
            if(!allowResize)throw new IllegalArgumentException("invalidaccess");
            state.resizeFontCache(bytes);
        }
        thresholds(state,low,high);
    }
}
