package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Bounded, opt-in call paths and samples. No references to operands or graphics. */
final class ProfileHistory {
    private static final int MAX_PATHS=2048, MAX_DEPTH=48, MAX_SAMPLES=512;

    static final class Path {
        private final int index, parent, procedure, depth;
        private int work;
        private long nanos;

        Path(int index,int parent,int procedure,int depth) {
            this.index=index;
            this.parent=parent;
            this.procedure=procedure;
            this.depth=depth;
        }

        void charge(int units,long elapsed) {
            work+=units;
            nanos+=elapsed;
        }
    }

    final Path root=new Path(0,-1,-1,0);
    private record Child(int parent,int procedure) {}
    private final HashMap<Child,Path> children=new HashMap<>();
    private final ArrayList<Path> paths=new ArrayList<>();
    private final ArrayList<ExecutionProfile.VmSample> samples=new ArrayList<>();
    private int stride=1, boundaries, lastWork, lastOffset;
    private long lastVm;
    boolean truncated;

    ProfileHistory() { paths.add(root); }

    Path enter(Path parent,int procedure) {
        var key=new Child(parent.index,procedure);
        Path path=children.get(key);
        if (path!=null) return path;
        if (paths.size()==MAX_PATHS || parent.depth==MAX_DEPTH) {
            truncated=true;
            return parent;
        }
        path=new Path(paths.size(),parent.index,procedure,parent.depth+1);
        paths.add(path);
        children.put(key,path);
        return path;
    }

    // Decimate old samples in place, keeping the initial boundary. The exact
    // peak and its originating token remain independent of this sample grid.
    void sample(int work,long vm,int offset) {
        lastWork=work;
        lastVm=vm;
        lastOffset=offset;
        if (boundaries++%stride!=0) return;
        if (samples.size()==MAX_SAMPLES) {
            for (int i=1;i<MAX_SAMPLES/2;i++) samples.set(i,samples.get(2*i));
            while (samples.size()>MAX_SAMPLES/2) samples.remove(samples.size()-1);
            stride*=2;
        }
        samples.add(new ExecutionProfile.VmSample(work,vm,offset));
    }

    List<ExecutionProfile.VmSample> timeline() {
        var result=new ArrayList<>(samples);
        if (!result.isEmpty() && (boundaries-1)%stride!=0)
            result.add(new ExecutionProfile.VmSample(lastWork,lastVm,lastOffset));
        return result;
    }

    List<ExecutionProfile.CallPath> paths() {
        var result=new ArrayList<ExecutionProfile.CallPath>(paths.size());
        for (var p:paths) result.add(new ExecutionProfile.CallPath(p.parent,p.procedure,p.work,p.nanos));
        return result;
    }
}
