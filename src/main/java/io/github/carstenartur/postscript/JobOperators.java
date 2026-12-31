package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.*;

/** Standalone jobs and bounded virtual console input (PLRM §§2.4.4, 3.7.7 and 8.2). */
final class JobOperators {
    private final State state;
    private final Interpreter outer;
    private boolean active;
    boolean echo;

    JobOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    void install(Dictionary system){
        system.put("start",state.builtInProcedure(Opcode.START));
    }

    private void startJob(){
        Object password=state.pop();
        bool(state.pop());
        if(password instanceof String||password instanceof PsString)state.readable(password);
        else integer(password);
        // No job server or persistent VM is exposed by this host.
        state.push(false);
    }

    private void executive(int depth){
        if(active)throw error("invalidaccess: recursive executive");
        if(depth>=ExecutionStack.HARD_DEPTH)throw error("execution nesting limit");
        var file=state.streams.openFile("%stdin","r");
        var previous=state.input;
        active=true;
        try{
            if(outer.languageLevel==LanguageLevel.COMPATIBILITY){
                // Legacy entry points expose one continuous input file.
                var cursor=new Lexer.Cursor(()->{
                    int b=file.read();
                    if(b>=0&&echo){state.tick();state.streams.stdout().write(b);}
                    return b;
                },outer.limit,outer.maxSourceChars);
                state.input=cursor;
                state.command(Command.of("prompt"),depth+1);
                outer.executeCursor(state,cursor,depth+1);
                return;
            }
            var input=file.cursor();
            while(input.peekByte()>=0){
                state.tick();
                state.command(Command.of("prompt"),depth+1);
                String source=input.statement(state.objectFormat!=0,outer.languageLevel);
                if(echo)state.diagnostics.text(source);
                var statement=new Lexer.Cursor(source,outer.limit,outer.maxSourceChars);
                state.input=statement;
                try{state.exitBoundary(()->state.runSource(statement,depth+1));}
                finally{
                    state.streams.closeFile(statement);
                    state.streams.resumeInput(previous);
                }
            }
        }finally{
            state.streams.resumeInput(previous);
            active=false;
            file.close();
        }
    }

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case STARTJOB -> startJob();
            case START -> {
                if(depth>=ExecutionStack.HARD_DEPTH)throw error("execution nesting limit");
                state.command(Command.of("executive"),depth+1);
            }
            case EXECUTIVE -> executive(depth);
            case QUIT -> throw new QuitSignal();
            default -> throw new AssertionError(opcode);
        }
    }
}
