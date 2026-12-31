package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Opcode;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.*;
import static io.github.carstenartur.postscript.Interpreter.State.*;

/** Graphics stack, clipping and VM-backed graphics state objects (PLRM §§4.2, 4.4). */
final class GraphicsStateOperators {
    private final State state;
    private final Interpreter outer;

    GraphicsStateOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    // Access views share a cell. Copies share the immutable snapshot until a cell is replaced.
    record GState(Cell value){}
    private record Snapshot(GraphicsState.Saved graphics,FontManager.FontSelection fonts){}
    static final class Cell {
        private Snapshot contents;
        Cell(Snapshot contents){this.contents=contents;}
    }
    private Snapshot capture(){
        return new Snapshot(state.graphics.snapshot(),state.fontManager.selection());
    }
    private void requireGlobal(Object value){
        if(!state.canStoreGlobally(value))throw error("invalidaccess");
    }
    private void tone(ToneMapping mapping){
        if(!mapping.builtin)requireGlobal(mapping.procedure);
    }
    private void checkTransfer(ToneMapping.Transfer transfer){
        tone(transfer.red);tone(transfer.green);tone(transfer.blue);tone(transfer.gray);
    }
    private void checkGlobal(Snapshot snapshot){
        var graphics=snapshot.graphics();
        if(!state.pages.canStoreGlobally(graphics.device()))throw error("invalidaccess");
        requireGlobal(graphics.dashSource());
        requireGlobal(snapshot.fonts().current());
        requireGlobal(snapshot.fonts().root());
        if(graphics.pattern()!=null)requireGlobal(graphics.pattern().definition());
        var colors=graphics.colors();
        if(colors.customSpace instanceof ColorOperators.ColorDefinition space&&!space.shared())
            throw error("invalidaccess");
        requireGlobal(colors.rendering);
        requireGlobal(colors.halftone);
        for(var screen:colors.screens)requireGlobal(screen.spot());
        checkTransfer(colors.requested);
        if(colors.transfer!=colors.requested)checkTransfer(colors.transfer);
        tone(colors.black);tone(colors.under);
    }
    private void replace(GState target,Snapshot next){
        var cell=target.value();
        if(state.globalObject(target))checkGlobal(next);
        else if(state.undoLog.active()){
            var old=cell.contents;
            state.undoLog.record(()->cell.contents=old);
        }
        cell.contents=next;
    }
    void copy(GState from,GState to){replace(to,from.value().contents);}
    private void setState(int depth){
        if(!(state.pop() instanceof GState g))throw error("typecheck");
        state.readable(g);
        var target=g.value().contents;
        boolean switching=state.pages.deactivateFor(target.graphics(),depth);
        state.graphics.apply(target.graphics());
        state.fontManager.restoreSelection(target.fonts());
        if(switching)state.pages.reactivatePage(depth);
    }
    void execute(Opcode opcode,int depth){
        var graphics=state.graphics;
        switch(opcode){
            case GSTATE -> {
                var snapshot=capture();
                if(state.globalAllocation)checkGlobal(snapshot);
                state.push(state.allocated(new GState(new Cell(snapshot))));
            }
            case CURRENTGSTATE -> {
                Object ref=state.popReference();
                if(!(ExecutionOverride.data(ref) instanceof GState g))throw error("typecheck");
                state.writable(g);
                replace(g,capture());
                state.push(ref);
            }
            case SETGSTATE -> setState(depth);
            case GSAVE -> {graphics.save();state.fontManager.savedFonts.add(state.fontManager.selection());}
            case GRESTORE,GRESTOREALL -> state.vmOperators.restoreGraphics(opcode==Opcode.GRESTOREALL,depth);
            case CLIPSAVE -> graphics.clipSave();
            case CLIPRESTORE -> graphics.clipRestore(state.vmOperators.savedClipBoundary());
            case INITCLIP -> graphics.initClip();
            case CLIPPATH -> graphics.clipPathOutline(outer.clipResolver==null?new PortablePathResolver():outer.clipResolver,outer.limit);
            case INITGRAPHICS -> graphics.initGraphics();
            case RECTCLIP -> graphics.rectClip(state.rectangleOperands());
            case CLIP,EOCLIP -> graphics.clip(opcode==Opcode.EOCLIP);
            case NULLDEVICE -> {
                if(state.textOperators.buildingGlyph()||state.patterns.paintingPattern)throw error("invalidaccess");
                graphics.nullDevice();
            }
            case CURRENTSTROKEADJUST -> state.push(graphics.strokeAdjust());
            case SETSTROKEADJUST -> graphics.strokeAdjust(bool(state.pop()));
            case CURRENTSMOOTHNESS -> state.stack.pushReal(graphics.smoothness());
            case SETSMOOTHNESS -> graphics.smoothness(state.stack.popNumber());
            default -> throw new AssertionError(opcode);
        }
    }
}
