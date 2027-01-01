package io.github.carstenartur.postscript;

import java.util.IdentityHashMap;

/**
 * Tracks explicitly registered VM allocations by identity and allocation epoch.
 *
 * PLRM §§3.7.2–3.7.3 and §8.2 (restore) govern local allocation lifetime and invalidrestore
 * checks against surviving references.
 */
final class VmObjectLifetime {
    // A view follows its backing allocation even when created after a later save.
    private static final class Birth {
        final Object owner;
        final long epoch;
        final Birth previous;
        java.util.ArrayList<Object> views;
        Birth(Object owner,long epoch,Birth previous){
            this.owner=owner;this.epoch=epoch;this.previous=previous;
        }
    }
    private final IdentityHashMap<Object,Birth> births=new IdentityHashMap<>();
    private Birth last;
    private long epoch;
    long checkpoint(){return epoch;}
    <T> T allocated(T value){
        if(!births.containsKey(value)){
            last=new Birth(value,++epoch,last);
            births.put(value,last);
        }
        return value;
    }
    <T> T view(T value,Object backing){
        var birth=births.get(backing);
        if(birth!=null&&value!=backing){
            if(birth.views==null)birth.views=new java.util.ArrayList<>();
            birth.views.add(value);
            births.put(value,birth);
        }
        return value;
    }
    void validate(long checkpoint,Iterable<?> roots,Runnable tick){
        for(Object root:roots){
            tick.run();
            if(newerThan(checkpoint,root))
                throw new IllegalArgumentException("invalidrestore");
        }
    }
    boolean newerThan(long checkpoint,Object value){
        var birth=births.get(Interpreter.ExecutionOverride.data(value));
        return birth!=null&&birth.epoch>checkpoint;
    }
    void discardAfter(long checkpoint){
        discardAfter(checkpoint,ignored->{});
    }
    void discardAfter(long checkpoint,java.util.function.Consumer<Object> discard){
        while(last!=null&&last.epoch>checkpoint){
            if(last.views!=null)for(var view:last.views)remove(view,discard);
            remove(last.owner,discard);
            last=last.previous;
        }
    }
    private void remove(Object value,java.util.function.Consumer<Object> discard){
        if(births.get(value)==last){
            births.remove(value);
            discard.accept(value);
        }
    }
}
