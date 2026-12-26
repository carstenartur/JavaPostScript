package io.github.carstenartur.postscript;

import java.util.IdentityHashMap;

/** Tracks explicitly registered VM allocations by identity and allocation epoch. */
final class VmObjectLifetime {
    private final IdentityHashMap<Object,Long> births=new IdentityHashMap<>();
    private long epoch;
    long checkpoint(){return epoch;}
    <T> T allocated(T value){
        births.putIfAbsent(value,++epoch);
        return value;
    }
    <T> T view(T value,Object backing){
        births.put(value,births.getOrDefault(backing,0L));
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
        Long birth=births.get(value);
        return birth!=null&&birth.longValue()>checkpoint;
    }
    void discardAfter(long checkpoint){
        births.values().removeIf(epochOfObject->epochOfObject>checkpoint);
    }
}
