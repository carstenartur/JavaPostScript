// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import static io.github.carstenartur.postscript.DebugSession.*;

/**
 * JVM transport for PLRM §3.5 execution. Only the worker touches live VM objects.
 * Each handoff publishes an immutable stop and waits for one request. A null
 * request unwinds the paused run without dispatching the pending instruction.
 */
final class LiveDebug implements Driver {
    private CompletableFuture<Stop> result=new CompletableFuture<>();
    private CompletableFuture<Request> next;
    private boolean resumed;

    @Override public Stop seek(Interpreter vm,Interpreter.State state,String source,Request request,boolean resume){
        if(resume)next.complete(request);
        else{
            resumed=false;
            state.suspension=this::pause;
            Thread.ofVirtual().name("PostScript debugger").start(()->run(vm,state,source,request));
        }
        return awaitStop();
    }

    private Stop awaitStop(){
        // PostScript failures are ordinary stops. Unexpected host failures retain
        // their cause in the completion exception from the worker.
        try{return result.join();}
        finally{result=new CompletableFuture<>();}
    }

    private void run(Interpreter vm,Interpreter.State state,String source,Request request){
        try{
            var end=vm.seek(state,source,request,false);
            next=null;
            result.complete(new Stop(end.frame(),end.trace(),end.drawings(),end.profile(),resumed));
        }catch(Throwable failure){
            next=null;
            result.completeExceptionally(failure);
        }
    }

    private Request pause(Interpreter.DebugFrame frame,View view){
        var input=new CompletableFuture<Request>();
        next=input;
        result.complete(new Stop(frame,view,List.of(),null,resumed));
        var request=input.join();
        resumed=true;
        return request;
    }

    @Override public boolean paused(){return next!=null;}

    @Override public void release(){
        next.complete(null);
        awaitStop();
    }
}
