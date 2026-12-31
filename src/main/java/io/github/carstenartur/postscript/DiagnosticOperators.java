package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.State;
import java.util.ArrayList;
import java.util.List;
import static io.github.carstenartur.postscript.Interpreter.*;
import static io.github.carstenartur.postscript.Interpreter.State.byteAt;

/** Job-local diagnostic output to the host-authorized standard stream (PLRM §8.2). */
final class DiagnosticOperators {
    private final State state;
    private final LanguageLevel level;

    DiagnosticOperators(State state,LanguageLevel level){
        this.state=state;
        this.level=level;
    }

    void install(Dictionary system){
        if(level==LanguageLevel.COMPATIBILITY)return;
        // These names are procedures. Bind must leave them late-bound.
        for(Opcode op:List.of(Opcode.PRINT_VALUE,Opcode.PRINT_LITERAL,Opcode.PROMPT))
            system.put(op.text,state.builtInProcedure(op));
    }

    void text(String text){
        var file=state.streams.stdout();
        for(int i=0;i<text.length();i++){
            state.tick();
            file.write(text.charAt(i)&255);
        }
    }

    private void string(Object value,boolean literal){
        int n=state.readableStringSize(value);
        var file=state.streams.stdout();
        if(literal)text("(");
        for(int i=0;i<n;i++){
            state.tick();
            int b=byteAt(value,i)&255;
            if(literal&&(b<32||b>126)){
                text("\\"+(char)('0'+(b>>6))+(char)('0'+((b>>3)&7))+(char)('0'+(b&7)));
            }else{
                if(literal&&(b=='('||b==')'||b=='\\'))text("\\");
                file.write(b);
            }
        }
        if(literal)text(")");
    }

    private void typeLabel(Object item){
        String type=state.typeName(item);
        text("-"+type.substring(0,type.length()-4)+"-");
    }

    private void literal(Object reference,List<Object> parents){
        state.tick();
        Object item=ExecutionOverride.data(reference);
        if(state.noAccessObjects.contains(item)||state.executeOnlyObjects.contains(item)){
            typeLabel(item);
            return;
        }
        switch(item){
            case Name name -> text("/"+name.text());
            case Opcode op -> text("--"+op.text+"--");
            case PsString str -> string(str,true);
            case String str -> string(str,true);
            case Procedure proc -> array(proc,proc.binaryBody(),parents,true);
            case List<?> list -> array(list,list,parents,false);
            case NullValue ignored -> text("null");
            case Boolean ignored -> text(state.valueText(item));
            case Double ignored -> text(state.valueText(item));
            case PsNumbers.WholeReal ignored -> text(state.valueText(item));
            case Command command -> text(command.text());
            default -> typeLabel(item);
        }
    }

    private void array(Object owner,List<?> cells,List<Object> parents,boolean procedure){
        // Compare by identity so self-referential arrays never invoke List.equals.
        for(Object parent:parents)if(parent==owner){typeLabel(owner);return;}
        if(parents.size()>=32){typeLabel(owner);return;}
        parents.add(owner);
        text(procedure?"{":"[");
        for(int i=0;i<cells.size();i++){
            if(i!=0)text(" ");
            literal(cells.get(i),parents);
        }
        text(procedure?"}":"]");
        parents.removeLast();
    }

    private void line(Object reference,boolean detailed){
        Object item=ExecutionOverride.data(reference);
        if(detailed)literal(item,new ArrayList<>());
        else if(item instanceof PsString||item instanceof String)string(item,false);
        else text(state.valueText(item));
        text("\n");
    }

    void execute(Opcode opcode){
        switch(opcode){
            case ECHO -> state.streams.echo=bool(state.pop());
            case PROMPT -> {
                int n=state.stack.size();
                text(level==LanguageLevel.COMPATIBILITY&&n!=0?"PS<"+n+">":"PS>");
                state.streams.flushOutput();
            }
            case STACK,PSTACK -> {
                var items=state.stack.snapshot();
                for(int j=items.size()-1;j>=0;j--)line(items.get(j),opcode==Opcode.PSTACK);
            }
            case PRINT_VALUE,PRINT_LITERAL -> line(state.pop(),opcode==Opcode.PRINT_LITERAL);
            default -> throw new AssertionError(opcode);
        }
    }
}
