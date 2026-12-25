package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Map;

/** Mutation hooks with no undo allocation when no checkpoint is active. */
final class VmMutations {
    private final VmUndoLog log;
    VmMutations(VmUndoLog log){this.log=log;}
    void set(List<Object> array,int index,Object value){
        if(log.active()){
            Object previous=array.get(index);
            log.record(()->array.set(index,previous));
        }
        array.set(index,value);
    }
    void put(Map<String,Object> dictionary,String key,Object value){
        if(log.active()){
            boolean present=dictionary.containsKey(key);
            Object previous=dictionary.get(key);
            log.record(()->{if(present)dictionary.put(key,previous);else dictionary.remove(key);});
        }
        dictionary.put(key,value);
    }
    void remove(Map<String,Object> dictionary,String key){
        if(log.active()&&dictionary.containsKey(key)){
            Object previous=dictionary.get(key);
            log.record(()->dictionary.put(key,previous));
        }
        dictionary.remove(key);
    }
}
