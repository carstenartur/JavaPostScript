// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Bounded, single-client debugger for an immutable program and interpreter configuration.
 * Steps count VM instructions (PLRM §§3.4–3.5), not source lines. A pause precedes
 * the next instruction. Close a session to release any retained input and filters.
 */
public final class DebugSession implements AutoCloseable {
    /** Object selectors start with # and refer to a deterministic trace ID within this run. */
    public enum Access { NONE, READ, WRITE, DELETE, SCOPE, MUTATE, ANY }
    public record Watch(Access access, String key) {
        public Watch {
            Objects.requireNonNull(access);
            if (key.length()>128 || (access!=Access.NONE && key.isEmpty()))
                throw Interpreter.error("invalid watch");
        }
        public static final Watch NONE=new Watch(Access.NONE,"");
    }

    /** maxDepth is -1 for unrestricted stepping. resumeFrom gates breakpoints and watches. */
    public record Request(int step,int resumeFrom,Set<Integer> breakpoints,boolean drawings,
                          ExecutionProfile.Condition profile,Watch watch,int maxDepth) {
        public Request {
            if(step<0 || resumeFrom<0 || maxDepth< -1 || breakpoints.size()>256)
                throw Interpreter.error("invalid debug target");
            breakpoints=Set.copyOf(breakpoints);
            Objects.requireNonNull(watch);
        }
        public static Request at(int step) {
            return new Request(step,0,Set.of(),false,null,Watch.NONE,-1);
        }
    }

    public record Event(String kind,String name,String scope,String before,String after,
                        int offset,int step,int object) {}
    public record Binding(String name,String scope,String value,int offset) {}
    /** Object-free immutable summaries. IDs are local to the execution. */
    public record View(int step,int offset,String op,OperandTrace.Snapshot before,OperandTrace.Snapshot after,
                       int beforeCount,int afterCount,List<Event> events,boolean eventsTruncated,
                       Binding binding,String reason,Map<String,String> memory,Map<String,String> graphics,
                       Map<String,String> fonts,Map<String,String> input,Map<String,String> error) {
        public View {
            events=List.copyOf(events);
            memory=Map.copyOf(memory);
            graphics=Map.copyOf(graphics);
            fonts=Map.copyOf(fonts);
            input=Map.copyOf(input);
            error=Map.copyOf(error);
        }
    }
    public record Stop(Interpreter.DebugFrame frame,View trace,List<DrawingTrace> drawings,
                       ExecutionProfile profile,boolean resumed) {
        public Stop { drawings=List.copyOf(drawings); }
    }

    private final Interpreter vm;
    private final String source;
    private final long calendarMillis=System.currentTimeMillis();
    private Interpreter.State checkpoint;
    private boolean closed;

    interface Driver {
        Stop seek(Interpreter vm,Interpreter.State state,String source,Request request,boolean resume);
        boolean paused();
        void release();
    }
    private final Driver driver;

    DebugSession(Interpreter vm,String source,Driver driver) {
        this.driver=driver;
        this.vm=vm;
        this.source=source;
    }

    /** Forward seeks retain the current execution. Backward navigation, earlier
     * breakpoint windows and fresh collectors start from the original input. */
    public Stop seek(Request request) {
        if(closed)throw new IllegalStateException("debug session closed");
        boolean keep=!request.drawings() && request.profile()==null;
        boolean resume=keep && checkpoint!=null && request.step()>checkpoint.debug.count
                && (request.resumeFrom()==checkpoint.debug.count+1
                    || request.breakpoints().isEmpty() && request.watch().access()==Access.NONE
                       && request.maxDepth()<0);
        if(!resume)release();
        var state=resume?checkpoint:vm.new State(null,request.drawings());
        state.parameters.calendarMillis=calendarMillis;
        checkpoint=null;
        try {
            if(keep && driver!=null){
                var stop=driver.seek(vm,state,source,request,resume);
                if(driver.paused())checkpoint=state;
                return stop;
            }
            var stop=vm.seek(state,source,request,resume);
            if(keep && (state.debug.pending!=null || state.debug.suspended) && stop.frame().failure()==null)checkpoint=state;
            return stop;
        } finally {
            if(checkpoint==null)state.streams.closeFilters();
        }
    }

    private void release() {
        var old=checkpoint;
        checkpoint=null;
        if(old!=null){
            try{if(driver!=null)driver.release();}
            finally{old.streams.closeFilters();}
        }
    }
    @Override public void close() {
        closed=true;
        release();
    }
}
