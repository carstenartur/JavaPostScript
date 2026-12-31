package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.*;
import static io.github.carstenartur.postscript.Interpreter.State.*;

/** Per-job VM operators and persistent graphics boundaries (PLRM §3.7). */
final class VmOperators {
    private final State state;
    private final Interpreter outer;
    static final int DEFAULT_THRESHOLD=8_000_000;

    VmOperators(State state,Interpreter outer){
        this.outer=outer;
        this.state=state;
    }

    record VmSave(VmUndoLog.Checkpoint token,long epoch,GraphicsState.Checkpoint graphics,
                  FontManager.FontSelection font,List<FontManager.FontSelection> fontStack,long units,
                  boolean packing,boolean global,int format,UserLimits limits) {}
    private final ArrayList<VmSave> vmSaves=new ArrayList<>();
    private void saveVm() {
        if(state.stack.size()==state.stack.limit())throw error("stackoverflow");
        var checkpoint=state.graphics.checkpoint();
        var token=state.undoLog.save();
        state.cmaps.saveCmapState();
        var save=new VmSave(token,state.lifetime.checkpoint(),checkpoint,
                state.fontManager.selection(),new ArrayList<>(state.fontManager.savedFonts),
                state.allocatedUnits,state.packing,state.globalAllocation,state.objectFormat,state.userLimits());
        vmSaves.add(state.lifetime.allocated(save));
        state.graphics.enterSavedState();
        state.push(save);
    }
    private int validateRestore(VmSave save) {
        int index=vmSaves.indexOf(save);
        if(index<0) throw error("invalidrestore");
        if(state.stack.size()>save.limits().operands()||state.dictionaries.size()>save.limits().dictionaries())
            throw error("invalidrestore");
        // An alias of the boundary itself becomes invalid, but only a newer
        // save object on the operand stack prevents this restore.
        state.stack.validateLifetime(state.lifetime,save.epoch(),save,state::tick);
        state.lifetime.validate(save.epoch(),state.dictionaries,state::tick);
        for(int i=0;i<state.executionFrames.size();i++){
            state.tick();
            if(pending.get(i)&&state.lifetime.newerThan(save.epoch(),state.executionFrames.get(i)))
                throw error("invalidrestore");
        }
        // A callback can invoke restore after read/write has popped its file.
        // Treat in-flight stages as roots before consuming the undo checkpoint.
        state.streams.validateRestore(save.epoch());
        return index;
    }
    private void restoreVm(Object value,int depth) {
        if(!(value instanceof VmSave save))throw error("typecheck");
        int index=validateRestore(save);
        boolean switching=state.pages.deactivateFor(save.graphics().state(),depth);
        // EndPage can alter the operand and dictionary stacks. Validate
        // all live roots again before discarding any local VM objects.
        if(switching)index=validateRestore(save);
        state.restoreLimits(save.limits());
        state.undoLog.restore(save.token());
        trim(false);
        if(!state.textOperators.buildingGlyph())state.stencils.clear();
        state.clearNativeFonts();
        state.graphics.restoreCheckpoint(save.graphics());
        state.fontManager.restoreSelection(save.font(),save.fontStack());
        state.lifetime.discardAfter(save.epoch(),state::discardObject);
        state.glyphBudget.retain(state.cmaps.bitmapCache,state.stencils);
        state.allocatedUnits=save.units();
        state.packing=save.packing();
        state.allocationMode(save.global());
        state.objectFormat=save.format();
        vmSaves.subList(index,vmSaves.size()).clear();
        if(switching)state.pages.reactivatePage(depth);
    }
    private VmSave graphicsBoundary(boolean all){
        // PLRM §8.2. A save is a persistent graphics boundary. Only
        // gsave frames created inside it may be popped by grestore.
        VmSave save=vmSaves.isEmpty()?null:vmSaves.getLast();
        if(!all&&save!=null&&state.fontManager.savedFonts.size()>save.fontStack().size())return null;
        return save;
    }
    GraphicsState.Saved savedClipBoundary(){
        var boundary=graphicsBoundary(false);
        return boundary==null?null:boundary.graphics().state();
    }
    void restoreGraphics(boolean all,int depth){
        VmSave save=graphicsBoundary(all);
        if(save==null&&state.fontManager.savedFonts.isEmpty()&&(all||outer.languageLevel!=LanguageLevel.COMPATIBILITY))return;
        var target=save==null?state.graphics.restoreTarget(all):save.graphics().state();
        boolean switching=state.pages.deactivateFor(target,depth);
        if(save!=null){
            if(vmSaves.isEmpty()||vmSaves.getLast()!=save)throw error("invalidrestore");
            state.graphics.restoreCheckpoint(save.graphics());state.fontManager.restoreSelection(save.font(),save.fontStack());
        }else{
            if(state.graphics.restoreTarget(all)!=target)throw error("invalidrestore");
            do{state.tick();state.graphics.restore();state.fontManager.restoreSelection(state.fontManager.savedFonts.removeLast());}
            while(all&&!state.fontManager.savedFonts.isEmpty());
        }
        if(switching)state.pages.reactivatePage(depth);
    }

    // Keep debugger frames intact while ignoring procedures whose last cell
    // is already executing. The latter have no remaining execution-stack root.
    private final BitSet pending=new BitSet();
    void enterProcedure(int index){pending.set(index);}
    void tailPosition(int index){pending.clear(index);}

    int threshold(Object value){
        int requested=state.parameterInt(value,-1,Integer.MAX_VALUE);
        return requested==-1?DEFAULT_THRESHOLD:requested;
    }

    // Release disposable references only. The host allocation ceiling must
    // never be bypassed by claiming that unreachable bytes were collected.
    private long localSinceTrim,globalSinceTrim;
    void allocated(long units,boolean shared){
        if(shared)globalSinceTrim+=units;
        else localSinceTrim+=units;
        if(state.vmReclaim==-2||(!shared&&state.vmReclaim==-1))return;
        if((shared?globalSinceTrim:localSinceTrim)>=state.vmThreshold)trim(shared);
    }
    private void trim(boolean includeGlobal){
        localSinceTrim=0;
        if(includeGlobal)globalSinceTrim=0;
        state.clearCachedCommands();
        state.userPaths.clearPathCache();
    }

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case SAVE -> saveVm();
            case RESTORE -> restoreVm(state.pop(),depth);
            case SETGLOBAL,SETSHARED -> state.allocationMode(bool(state.pop()));
            case CURRENTGLOBAL,CURRENTSHARED -> state.push(state.globalAllocation);
            case SCHECK,GCHECK -> state.push(state.canStoreGlobally(state.pop()));
            case SETVMTHRESHOLD -> state.vmThreshold=threshold(state.pop());
            case VMRECLAIM -> {
                int mode=state.parameterInt(state.pop(),-2,2);
                if(mode<=0)state.vmReclaim=mode;
                else {
                    trim(mode==2);
                    state.clearNativeFonts();
                }
            }
            case VMSTATUS -> {
                if(state.stack.limit()-state.stack.size()<3)throw error("stackoverflow");
                boolean shared=state.globalAllocation;
                long used=shared?state.globalUnits:state.allocatedUnits;
                long other=shared?state.allocatedUnits:state.globalUnits;
                long ceiling=shared?state.maxGlobalVm:state.maxLocalVm;
                state.push((double)vmSaves.size());
                state.push((double)used);
                state.push((double)Math.min(ceiling,state.hardVm-other));
            }
            default -> throw new AssertionError(opcode);
        }
    }
}
