package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Pattern construction, selection and tiling (PLRM §4.9). */
final class PatternOperators {
    private final State state;
    private final Interpreter outer;

    PatternOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    record Instance(GraphicsState.Saved graphics,FontManager.FontSelection font,GraphicsModel.Matrix matrix,
                    VirtualFile stream,int offset){}
    private final Set<Dictionary> active=Collections.newSetFromMap(new IdentityHashMap<>());
    boolean paintingPattern;
    boolean uncoloredPattern;
    void selectPattern(Object value){
        if(!(value instanceof Dictionary d))throw error("typecheck");
        state.readable(d);
        if(d.patternInstance==null)throw error("typecheck");
        var base=state.graphics.patternSpace()?state.graphics.patternBase():state.graphics.space();
        boolean stencil=integer(d.get("PatternType"))==1&&integer(d.get("PaintType"))==2;
        if(stencil){
            if(base==null)throw error("rangecheck: uncolored pattern requires a base color space");
            state.colors.popDeviceColor(base);
        }
        state.graphics.setPatternSpace(base);
        state.graphics.setPattern(new PatternPaint(d,d.patternInstance.matrix(),stencil));
    }
    void paintPattern(List<GraphicsModel.Segment> target,GraphicsModel.Paint paint,int depth){
        var pattern=state.graphics.pattern();
        if(pattern==null){
            if(outer.languageLevel==LanguageLevel.COMPATIBILITY)throw error("undefinedresult: pattern not selected");
            return;
        }
        if(paint==GraphicsModel.Paint.STROKE){
            if(outer.clipResolver==null)throw error("unsupported: pattern stroke requires outline provider");
            var stroke=new GraphicsModel.Drawing(target,paint,state.graphics.color(),state.graphics.width(),state.graphics.matrix(),state.graphics.miterLimit(),state.graphics.lineCap(),state.graphics.lineJoin(),state.graphics.dash(),state.graphics.dashOffset());
            target=outer.clipResolver.stroke(stroke,Math.min(outer.limit,100000));paint=GraphicsModel.Paint.FILL;
        }
        if(target.isEmpty())return;
        var d=pattern.definition();
        var instance=d.patternInstance;
        if(active.contains(d)||active.size()>=16)throw error("limitcheck: nested patterns");
        if(integer(d.get("PatternType"))==2){
            var checkpoint=state.graphics.checkpoint();
            try{
                state.graphics.clipPath(target,paint==GraphicsModel.Paint.EVEN_ODD_FILL);
                state.graphics.clearPattern();
                state.graphics.setMatrix(pattern.matrix());
                if(!(d.get("Shading") instanceof Dictionary shading))throw error("typecheck");
                state.readable(shading);
                if(instance.stream()!=null)instance.stream().seek(instance.offset());
                state.shadings.shade(shading,target,paint);
            }finally{state.graphics.restoreCheckpoint(checkpoint);}
            return;
        }
        double[] box=state.numberArray(d.get("BBox"),4);
        if(box[2]<=box[0]||box[3]<=box[1])throw error("rangecheck");
        double sx=Math.abs(number(d.get("XStep"))),sy=Math.abs(number(d.get("YStep")));
        boolean previousStencil=uncoloredPattern,previousPaint=paintingPattern;
        var saved=state.graphics.checkpoint();var savedFont=state.fontManager.selection();var userFontStack=new ArrayList<>(state.fontManager.savedFonts);
        try{
            var bounds=state.graphics.pageBounds(target);if(!Double.isFinite(bounds[0]))return;
            var clipBounds=state.graphics.clipBounds();bounds[0]=Math.max(bounds[0],clipBounds[0]);bounds[1]=Math.max(bounds[1],clipBounds[1]);bounds[2]=Math.min(bounds[2],clipBounds[2]);bounds[3]=Math.min(bounds[3],clipBounds[3]);
            if(bounds[0]>=bounds[2]||bounds[1]>=bounds[3])return;
            state.graphics.clipPath(target,paint==GraphicsModel.Paint.EVEN_ODD_FILL);
            state.graphics.setMatrix(pattern.matrix());var inv=state.graphics.inverseMatrix();var cover=ShadingPainter.transformedBounds(bounds,inv);
            double firstX=Math.floor((cover[0]-box[2])/sx)+1,lastX=Math.ceil((cover[2]-box[0])/sx)-1;
            double firstY=Math.floor((cover[1]-box[3])/sy)+1,lastY=Math.ceil((cover[3]-box[1])/sy)-1;
            double nx=lastX-firstX+1,ny=lastY-firstY+1;
            if(nx<=0||ny<=0)return;
            if(!Double.isFinite(nx*ny)||nx*ny>Math.min(outer.limit,4096)||Math.abs(firstX)>1e12||Math.abs(lastX)>1e12||Math.abs(firstY)>1e12||Math.abs(lastY)>1e12)throw error("limitcheck: tiles");
            state.graphics.beginTile(instance.graphics(),pattern.uncolored());
            active.add(d);
            var tileCheckpoint=state.graphics.checkpoint();var proc=procedure(d.get("PaintProc"));
            paintingPattern=true;uncoloredPattern=pattern.uncolored();
            for(int y=0;y<(int)ny;y++)for(int x=0;x<(int)nx;x++){
                state.tick();state.graphics.restoreCheckpoint(tileCheckpoint);state.fontManager.restoreSelection(instance.font(),userFontStack);
                state.graphics.clearPattern();
                // The saved underlying device space retains all original components.
                state.graphics.setMatrix(pattern.matrix().concat(new GraphicsModel.Matrix(1,0,0,1,(firstX+x)*sx,(firstY+y)*sy)));
                state.graphics.tileClip(new double[]{box[0],box[1],box[2]-box[0],box[3]-box[1]},uncoloredPattern);
                state.push(d);state.runProcedure(proc,depth+1);
            }
        }finally{active.remove(d);paintingPattern=previousPaint;uncoloredPattern=previousStencil;state.graphics.restoreCheckpoint(saved);state.fontManager.restoreSelection(savedFont,userFontStack);}
    }

    static Object required(Dictionary d,String key){
        if(!d.containsKey(key))throw error("undefined: "+key);
        return d.get(key);
    }

    void execute(Opcode opcode){
        switch(opcode){
            case SETPATTERN -> {state.colors.checkColorChange();selectPattern(state.pop());}
            case SHFILL -> {Object shading=state.pop();if(!(shading instanceof Dictionary d))throw error("typecheck");state.shadings.shade(d);}
            case MAKEPATTERN -> {
                var transform=state.matrix(state.pop());
                if(!(state.pop() instanceof Dictionary source)) throw error("typecheck");
                state.readable(source);
                VirtualFile stream=null;
                int type=state.parameterInt(required(source,"PatternType"),1,2);
                if(type==2){
                    if(outer.languageLevel==LanguageLevel.LEVEL_2)throw error("rangecheck");
                    if(!(required(source,"Shading") instanceof Dictionary shading))throw error("typecheck");
                    state.readable(shading);
                    Object data=shading.get("DataSource");
                    if(data!=null&&state.streams.isFile(data)){
                        if(!(FileView.forReading(data) instanceof VirtualFile file))throw error("ioerror");
                        stream=file;
                    }
                }else{
                    state.parameterInt(required(source,"PaintType"),1,2);
                    state.parameterInt(required(source,"TilingType"),1,3);
                    double[] box=state.numberArray(required(source,"BBox"),4);
                    if(box[2]<=box[0]||box[3]<=box[1])throw error("rangecheck");
                    if(number(required(source,"XStep"))==0||number(required(source,"YStep"))==0) throw error("rangecheck");
                    state.controlProcedure(required(source,"PaintProc"));
                }
                var result=state.allocatedLocal(new Dictionary(source.size()+2));
                for(var entry:source.entrySet()) {state.tick();result.put(entry.getKey(),entry.getValue());}
                var m=state.graphics.matrix().concat(transform);
                var patternMatrix=state.allocatedLocal(new PsArray(new Object[]{m.a(),m.b(),m.c(),m.d(),m.e(),m.f()}));
                state.readOnlyObjects.add(patternMatrix);
                result.put("PatternMatrix",patternMatrix);
                var token=state.allocatedLocal(new Dictionary());
                state.noAccessObjects.add(token);
                result.put("Implementation",token);
                result.patternInstance=new Instance(state.graphics.patternSnapshot(),state.fontManager.selection(),m,
                        stream,stream==null?0:stream.position());
                result.readOnly=true;
                state.push(result);
            }
            default -> throw new AssertionError(opcode);
        }
    }
}
