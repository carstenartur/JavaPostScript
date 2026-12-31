package io.github.carstenartur.postscript;

import java.util.ArrayList;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.*;
import static io.github.carstenartur.postscript.Interpreter.State.arrayItems;

/** Uncached form execution, PLRM §§4.7 and 8.2. */
final class FormOperator {
    private final State state;

    FormOperator(State state){
        this.state=state;
    }

    private static Object required(Dictionary form,String key){
        if(!form.containsKey(key))throw error("undefined");
        return form.get(key);
    }

    void execute(int depth){
        if(!(state.pop() instanceof Dictionary form))throw error("typecheck");
        state.readable(form);
        if(integer(required(form,"FormType"))!=1)throw error("rangecheck: form type");
        // Even a frozen form can have writable array aliases. Validate the
        // live operands on every call, independently of any private entry.
        Object box=required(form,"BBox");
        var bounds=arrayItems(box);
        state.readable(box);
        if(bounds.size()!=4)throw error("rangecheck");
        double x=number(bounds.get(0)),y=number(bounds.get(1));
        double w=number(bounds.get(2))-x,h=number(bounds.get(3))-y;
        if(w<0||h<0)throw error("rangecheck");
        var matrix=state.matrix(required(form,"Matrix"));
        var paint=state.controlProcedure(required(form,"PaintProc"));
        state.initializeForm(form);

        var graphics=state.graphics;
        var saved=graphics.checkpoint();
        var font=state.fontManager.selection();
        var fonts=new ArrayList<>(state.fontManager.savedFonts);
        boolean previous=state.patterns.paintingPattern;
        try{
            state.snapshots.execute(Opcode.GSAVE,depth);
            graphics.concat(matrix);
            graphics.rectClip(new double[]{x,y,w,h});
            state.patterns.paintingPattern=true;
            state.push(form);
            state.runProcedure(paint,depth+1);
        }finally{
            state.patterns.paintingPattern=previous;
            graphics.restoreCheckpoint(saved);
            state.fontManager.restoreSelection(font,fonts);
        }
    }
}
