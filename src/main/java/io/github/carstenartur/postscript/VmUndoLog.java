package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;

/**
 * Execution-local undo journal. Checkpoints are identity tokens, not offsets.
 *
 * PLRM §3.7.3 defines nested save and restore boundaries. Recording inverse operations is the
 * local strategy for undoing writes in reverse order.
 */
final class VmUndoLog {
    static final class Checkpoint {
        private final int offset;
        private Checkpoint(int offset){this.offset=offset;}
    }
    private final List<Runnable> entries=new ArrayList<>();
    private final List<Checkpoint> checkpoints=new ArrayList<>();
    private final Runnable tick;
    VmUndoLog(Runnable tick){this.tick=tick;}
    boolean active(){return !checkpoints.isEmpty();}
    Checkpoint save(){
        if(checkpoints.size()>=128) throw new IllegalArgumentException("limitcheck");
        var checkpoint=new Checkpoint(entries.size());
        checkpoints.add(checkpoint);
        return checkpoint;
    }
    void record(Runnable undo){
        if(active()){tick.run();entries.add(undo);}
    }
    void restore(Checkpoint checkpoint){
        int index=checkpoints.indexOf(checkpoint);
        if(index<0) throw new IllegalArgumentException("invalidrestore");
        // Charge before mutation so budget exhaustion cannot leave a partial rollback.
        for(int i=entries.size();i>checkpoint.offset;i--) tick.run();
        for(int i=entries.size()-1;i>=checkpoint.offset;i--) entries.get(i).run();
        entries.subList(checkpoint.offset,entries.size()).clear();
        checkpoints.subList(index,checkpoints.size()).clear();
    }
}
