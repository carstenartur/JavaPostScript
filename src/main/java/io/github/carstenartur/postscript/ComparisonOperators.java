package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Object comparisons and logical operators for one job. */
final class ComparisonOperators {
    private final State state;

    ComparisonOperators(State state){
        this.state=state;
    }

    // PLRM §8.2. Ordered comparisons accept numbers or two readable byte
    // strings. Names participate in equality only. Charge long common
    // prefixes to the job without copying both string intervals.
    private int orderedComparison(Object a,Object b){
        if(PsNumbers.numeric(a)&&PsNumbers.numeric(b))
            return Double.compare(number(a)+0d,number(b)+0d);
        if(!(a instanceof PsString||a instanceof String)||!(b instanceof PsString||b instanceof String))
            throw error("typecheck");
        return compareBytes(a,b);
    }

    private int compareBytes(Object a,Object b){
        if(a instanceof PsString)state.readable(a);else a=state.comparisonText(a);
        if(b instanceof PsString)state.readable(b);else b=state.comparisonText(b);
        int n=a instanceof PsString x?x.length():((String)a).length();
        int m=b instanceof PsString y?y.length():((String)b).length();
        for(int i=0;i<Math.min(n,m);i++){
            state.tick();
            int left=a instanceof PsString x?x.get(i):((String)a).charAt(i);
            int right=b instanceof PsString y?y.get(i):((String)b).charAt(i);
            if(left!=right)return left-right;
        }
        return n-m;
    }

    boolean equal(Object a,Object b){
        boolean equal;
        var left=arrayCells(a);var right=arrayCells(b);
        if(state.streams.isFile(a)||state.streams.isFile(b))equal=FileView.stream(a)==FileView.stream(b);
        else if(left!=null&&right!=null)equal=left.sameInterval(right);
        else if(a instanceof Dictionary||a instanceof List<?>||a instanceof Procedure||
           b instanceof Dictionary||b instanceof List<?>||b instanceof Procedure) equal=a==b;
        else if(PsNumbers.numeric(a)&&PsNumbers.numeric(b)) equal=PsNumbers.equal(number(a),number(b));
        else if(state.textual(a)&&state.textual(b))equal=compareBytes(a,b)==0;
        else equal=a.equals(b);
        return equal;
    }

    void execute(Opcode opcode){
        switch(opcode){
            case EQ, NE -> {
                Object b=state.pop(),a=state.pop();
                boolean equal=equal(a,b);
                state.push(opcode==Opcode.EQ?equal:!equal);
            }
            case LE, GE, LT, GT -> {
                Object b=state.pop(),a=state.pop();
                int cmp=orderedComparison(a,b);
                state.push(switch(opcode){case LE->cmp<=0;case GE->cmp>=0;case LT->cmp<0;default->cmp>0;});
            }
            case AND, OR, XOR -> {
                Object b=state.pop(),a=state.pop();
                if(a instanceof Boolean x && b instanceof Boolean y) {
                    state.push(switch(opcode){case AND->x&y;case OR->x|y;default->x^y;});
                } else {
                    int x=integer(a),y=integer(b);
                    state.push((double)switch(opcode){case AND->x&y;case OR->x|y;default->x^y;});
                }
            }
            case NOT -> {Object a=state.pop();if(a instanceof Boolean b) state.push(!b);else state.push((double)~integer(a));}
            case BITSHIFT -> {
                Object count=state.pop(),operand=state.pop();
                int shift=integer(count),value=integer(operand);
                state.push((double)(shift>=32||shift<=-32?0:shift>=0?value<<shift:value>>>-shift));
            }
            default -> throw new AssertionError(opcode);
        }
    }
}
