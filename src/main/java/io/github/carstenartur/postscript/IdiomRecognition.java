package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.ExecutionOverride;
import io.github.carstenartur.postscript.Interpreter.Procedure;
import io.github.carstenartur.postscript.Interpreter.State;
import java.util.List;

/** PLRM §3.12.1. Compare only after operator replacement in the candidate has finished. */
final class IdiomRecognition {
    private IdiomRecognition(){}

    static Procedure find(State state,Procedure candidate,Dictionary directory,Dictionary shadow){
        if(directory==null)return null;
        for(var entry:directory.entrySet()){
            state.tick();
            if(shadow!=null&&shadow.containsKey(entry.getKey()))continue;
            if(!(ExecutionOverride.data(entry.getValue()) instanceof Dictionary set))continue;
            state.readable(set);
            for(Object pair:set.values()){
                state.tick();
                if(!(pair instanceof List<?> values)||values.size()!=2)continue;
                state.readable(pair);
                if(values.get(0) instanceof Procedure template&&values.get(1) instanceof Procedure replacement
                        &&(!state.globalObject(candidate)||state.globalObject(replacement))
                        &&matches(state,candidate,template,0))return replacement;
            }
        }
        return null;
    }

    private static boolean matches(State state,Object a,Object b,int depth){
        state.tick();
        if(state.comparisons.equal(a,b))return true;
        if(depth>=10||!(a instanceof Procedure||a instanceof List<?>)
                ||!(b instanceof Procedure||b instanceof List<?>))return false;
        state.readable(a);
        state.readable(b);
        var left=State.arrayItems(a);
        var right=State.arrayItems(b);
        if(left.size()!=right.size())return false;
        for(int i=0;i<left.size();i++){
            if(!matches(state,ExecutionOverride.data(left.get(i)),ExecutionOverride.data(right.get(i)),depth+1))
                return false;
        }
        return true;
    }
}
