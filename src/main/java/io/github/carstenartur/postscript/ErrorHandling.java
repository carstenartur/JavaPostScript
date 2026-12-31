package io.github.carstenartur.postscript;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.*;

/** PLRM §3.11. Per-job handler dispatch, stack recovery and error reporting. */
final class ErrorHandling {
    private final State state;
    private final Interpreter outer;
    private final Dictionary errorDictionary=new Dictionary();
    private final HandlerDictionary errorHandlers=new HandlerDictionary();
    record ParameterDetail(String key,Object value){}
    private ParameterDetail pendingParameter;

    ErrorHandling(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    boolean custom(String name){return errorHandlers.custom(name);}

    private static final Set<String> CATCHABLE=Set.of("configurationerror","dictfull","typecheck","rangecheck","stackunderflow","stackoverflow","undefined","undefinedresult","invalidaccess","invalidrestore","invalidfont","invalidexit","nocurrentpoint","unmatchedmark","syntaxerror","ioerror","undefinedfilename","invalidfileaccess","undefinedresource","dictstackunderflow","dictstackoverflow");
    // A handler can be obtained from errordict, saved and invoked by a replacement.
    // Keep its identity separate from the revision of the dictionary holding it.
    private static final class HandlerDictionary extends Dictionary {
        private static final long serialVersionUID=1L;
        private boolean dirty=true,defaults;
        @Override public Object put(Object key,Object value){dirty=true;return super.put(key,value);}
        @Override public Object remove(Object key){dirty=true;return super.remove(key);}
        boolean custom(String key) {
            Object value=get(key);
            return value!=null&&(!(value instanceof Procedure p)||!key.equals(p.standardHandler));
        }
        boolean usesDefaults(){
            if(dirty){
                defaults=true;
                for(Object item:keySet()){
                    if(item instanceof String key&&!"handleerror".equals(key)&&custom(key)){defaults=false;break;}
                }
                dirty=false;
            }
            return defaults;
        }
    }
    void install(){
        // PLRM §8.1. Reserved errors also have entries. Installation does
        // not make job limits, timeouts, or VM failures recoverable.
        var names=new HashSet<>(CATCHABLE);
        names.addAll(List.of("execstackoverflow","handleerror",
                "interrupt","limitcheck","timeout","unregistered","VMerror"));
        for(String name:names){
            var handler=new Procedure(List.of(),name);
            state.executeOnlyObjects.add(handler);
            errorHandlers.put(name,handler);
        }
        errorDictionary.put("newerror",false);
        if(outer.languageLevel!=LanguageLevel.LEVEL_1){
            errorDictionary.put("recordstacks",true);
            errorDictionary.put("binary",false);
            errorDictionary.put("errorinfo",NullValue.INSTANCE);
        }
        state.system.put("$error",errorDictionary);
        state.system.put("errordict",errorHandlers);
    }
    void invoke(Opcode op,int depth){
        if(state.stoppedDepth==0&&errorHandlers.usesDefaults()){state.operatorBody(op,depth);return;}
        for(int j=0;j<state.stack.size();j++)state.tick();
        var before=state.stack.snapshot();
        try{state.operatorBody(op,depth);}
        catch(IllegalArgumentException ex){
            String message=ex.getMessage();if(message==null)throw ex;
            String name=message.split("[: ]",2)[0];
            if(!(ex instanceof PsNumbers.LiteralOverflow||ex instanceof BitmapFontCache.Full||ex instanceof GraphicsState.PathLimit||ex instanceof GraphicsState.SaveLimit||ex instanceof BinaryObjectWriter.GraphLimit||ex instanceof SpotScreen.CellLimit)&&!CATCHABLE.contains(name))throw ex;
            if(state.stoppedDepth==0&&!errorHandlers.custom(name))throw ex;
            if(name.equals("stackoverflow")){
                stackOverflow(before,op,depth);
                return;
            }
            state.stack.clear();for(Object value:before)state.push(value);
            if(name.equals("dictstackoverflow")){
                // PLRM §8.2, dictstackoverflow. The handler runs in the base environment.
                boolean wasGlobal=state.globalAllocation;
                state.allocationMode(false);
                try{
                    var snapshot=state.allocated(new PsArray(state.dictionaries.toArray()));
                    state.clearDictionaryStack();
                    if(state.stack.size()>=state.stack.limit()){
                        stackOverflow(before,op,depth);
                        return;
                    }
                    state.push(snapshot);
                }finally{state.allocationMode(wasGlobal);}
            }
            ParameterDetail detail=null;
            if(ex instanceof ParameterError fault&&!before.isEmpty()&&before.getLast() instanceof Dictionary params)
                detail=new ParameterDetail(fault.key,params.getOrDefault(fault.key,NullValue.INSTANCE));
            dispatch(name,ex instanceof SystemNames.Unassigned missing?missing.command():op,depth,detail);
        }
    }
    // PLRM §8.2, stackoverflow. Only the job-selected operand limit is recoverable.
    private void stackOverflow(List<Object> before,Object command,int depth){
        if(state.stack.limit()==outer.limit||state.stack.limit()<2)throw error("stackoverflow");
        boolean wasGlobal=state.globalAllocation;
        state.allocationMode(false);
        try{
            var saved=state.allocated(new PsArray(before.toArray()));
            state.stack.clear();
            state.push(saved);
        }finally{state.allocationMode(wasGlobal);}
        dispatch("stackoverflow",command,depth,null);
    }
    void literalOverflow(Object item,int depth){
        if(state.stoppedDepth==0&&!errorHandlers.custom("stackoverflow"))throw error("stackoverflow");
        for(int i=0;i<state.stack.size();i++)state.tick();
        stackOverflow(state.stack.snapshot(),item,depth);
    }
    void unassigned(SystemNames.Unassigned missing,int depth){
        if(state.stoppedDepth==0&&!custom("undefined"))throw missing;
        dispatch("undefined",missing.command(),depth,null);
    }

    // On a second overflow the handler cannot call itself recursively.
    void nestedOverflow(Object object){recordError("execstackoverflow",object);}

    void dispatch(String name,Object command,int depth,ParameterDetail parameter){
        state.settleErrorProfile();
        // Handlers are ordinary procedures. A nested stopped context can
        // recover a second error before delegating the original one.
        if(depth>=ExecutionStack.HARD_DEPTH)throw error("execution nesting limit");
        var previous=pendingParameter;
        pendingParameter=parameter;
        try{
            if(errorHandlers.custom(name)){
                state.push(command);
                state.executeValue(errorHandlers.get(name),depth+1);
            }else recordError(name,command);
        }finally{pendingParameter=previous;}
    }
    void standard(String handler){
        if("handleerror".equals(handler))handleError();
        else recordError(handler,state.pop());
    }
    private void recordError(String name,Object command){
        if(state.stoppedDepth==0)throw error(name);
        state.allocationMode(false);
        state.mutations.put(errorDictionary,"newerror",true);
        state.mutations.put(errorDictionary,"errorname",new Name(name));
        state.mutations.put(errorDictionary,"command",command);
        if(outer.languageLevel!=LanguageLevel.LEVEL_1){
            var detail=pendingParameter;
            Object info=detail==null?NullValue.INSTANCE:
                    state.allocated(new PsArray(new Object[]{state.keyObject(detail.key),detail.value}));
            state.mutations.put(errorDictionary,"errorinfo",info);
        }
        if(outer.languageLevel==LanguageLevel.LEVEL_1||Boolean.TRUE.equals(errorDictionary.get("recordstacks"))){
            state.mutations.put(errorDictionary,"ostack",state.allocated(new PsArray(state.stack.snapshot().toArray())));
            state.mutations.put(errorDictionary,"dstack",state.allocated(new PsArray(state.dictionaries.toArray())));
            state.mutations.put(errorDictionary,"estack",state.allocated(new PsArray(state.executionFrames.snapshot().toArray())));
        }
        throw new StopSignal();
    }
    // PLRM §§3.11.2, 3.14.6. A host may authorize an in-memory stdout.
    // Never serialize the contents of a composite object supplied by the job.
    private void handleError(){
        if(Boolean.TRUE.equals(errorDictionary.get("newerror"))&&outer.fileSystem!=null&&outer.fileSystem.writable("%stdout")){
            Object name=errorDictionary.get("errorname");
            if(!(name instanceof Name))name=new Name("unknownerror");
            Object command=switch(errorDictionary.get("command")){
                case Opcode op->new Name(op.text);
                case Command cmd->new Name(cmd.text());
                case Name n->n;
                case Double d->d;
                case Boolean b->b;
                case null,default->new Name("unknown");
            };
            if(state.objectFormat!=0&&Boolean.TRUE.equals(errorDictionary.get("binary")))
                state.objects.outputObject(state.streams.stdout(),List.of(new Name("Error"),name,command,false),250);
            else{
                state.diagnostics.text("Error /");
                state.diagnostics.text(state.valueText(name));
                state.diagnostics.text(" in ");
                state.diagnostics.text(state.valueText(command));
                state.diagnostics.text("\n");
            }
        }
        state.mutations.put(errorDictionary,"newerror",false);
        if(outer.languageLevel!=LanguageLevel.LEVEL_1)state.mutations.put(errorDictionary,"errorinfo",NullValue.INSTANCE);
    }
}
