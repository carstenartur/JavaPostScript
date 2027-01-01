package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Command;
import io.github.carstenartur.postscript.Interpreter.Name;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.error;

/**
 * Name-valued operands are data even when the executable attribute is set.
 *
 * PLRM §§3.3.2, 3.3.8 and 3.5.5 distinguish a name used as an operand from a name encountered by
 * the interpreter for execution.
 */
final class NameOperands {
    private NameOperands(){}

    static Name literal(Object value){
        if(value instanceof Name name)return name;
        if(value instanceof Command command)return new Name(command.text());
        throw error("typecheck");
    }

    static String text(State state,Object value){
        if(value instanceof PsString||value instanceof String){
            state.readable(value);
            return value.toString();
        }
        return literal(value).text();
    }
}
