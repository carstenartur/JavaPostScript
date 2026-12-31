package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;

/** User path decoding, cache, painting and hit tests (PLRM §§4.5–4.6). */
final class UserPathOperators {
    private final State state;
    private final Interpreter outer;

    UserPathOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
        userPathMax=Math.min(100000,outer.limit);
        userPathItem=defaultItemLimit();
    }

    int userPathMax,userPathItem,userPathBytes;
    private int defaultItemLimit(){return Math.min(10000,outer.limit);}
    int itemLimit(Object value){
        return Math.min(outer.limit,state.parameterInt(value,0,Integer.MAX_VALUE));
    }
    private void setCacheParams(){
        int count=state.stack.countToMark(Mark.ARRAY);
        int limit=count==0?defaultItemLimit():itemLimit(state.pop());
        for(int i=1;i<count;i++){state.tick();state.pop();}
        state.pop();
        userPathItem=limit;
    }
    record PathCacheKey(List<?> definition,GraphicsModel.Matrix matrix,double flatness,boolean pageDevice){}
    record CachedPath(List<GraphicsModel.Segment> segments,int bytes){}
    final LinkedHashMap<PathCacheKey,CachedPath> userPathCache=new LinkedHashMap<>();
    void clearPathCache(){userPathCache.clear();userPathBytes=0;}
    void trimPathCache(int needed){
        while(!userPathCache.isEmpty()&&((long)userPathBytes+needed>userPathMax||needed>0&&userPathCache.size()>=256)){
            var entry=userPathCache.entrySet().iterator().next();userPathBytes-=entry.getValue().bytes();userPathCache.remove(entry.getKey());
        }
    }
    private static boolean string(Object value){return value instanceof PsString||value instanceof String;}
    private static boolean encoded(List<?> list){return list.size()==2&&string(list.getLast());}

    PathCacheKey pathCacheKey(Object value){
        List<?> list=value instanceof Procedure p?p.body():value instanceof List<?> a?a:null;
        if(list==null||list.isEmpty())return null;
        List<?> key;
        if(encoded(list)){
            String ops=state.textOperand(list.getLast());
            if(ops.isEmpty()||ops.charAt(0)!=11)return null;
            Object source=list.getFirst();
            if(string(source)){
                String bytes=state.textOperand(source);
                if(2L*bytes.length()+2L*ops.length()>userPathItem)return null;
                key=List.of(bytes,ops);
            }else{
                state.readable(source);
                var nums=arrayItems(source);
                if(32L*nums.size()+2L*ops.length()>userPathItem)return null;
                var copy=new ArrayList<Double>();
                for(Object n:nums){state.tick();copy.add(number(n));}
                key=List.of(List.copyOf(copy),ops);
            }
        }else{
            if(list.getFirst()!=Opcode.UCACHE&&!(list.getFirst() instanceof Command cmd&&cmd.opcode()==Opcode.UCACHE)&&!(list.getFirst() instanceof Name n&&n.text().equals("ucache")))return null;
            if(32L*list.size()>userPathItem)return null;var copy=new ArrayList<Object>();for(Object item:list){state.tick();if(PsNumbers.numeric(item)||item instanceof Opcode||item instanceof Name||item instanceof Command)copy.add(item);else return null;}key=List.copyOf(copy);
        }
        return new PathCacheKey(key,state.graphics.matrix(),state.graphics.flatness(),state.graphics.hasPageDevice());
    }
    private Opcode pathOpcode(Object value){
        Opcode op=value instanceof Opcode o?o:value instanceof Name n?Opcode.BY_NAME.get(n.text()):value instanceof Command c?c.opcode():null;
        if(op==null)throw error("typecheck: user path operator");
        return switch(op){case SETBBOX,MOVETO,RMOVETO,LINETO,RLINETO,CURVETO,RCURVETO,ARC,ARCN,ARCT,CLOSEPATH,UCACHE->op;default->throw error("typecheck: user path operator");};
    }
    private int pathArity(Opcode op){return switch(op){case SETBBOX->4;case MOVETO,RMOVETO,LINETO,RLINETO->2;case CURVETO,RCURVETO->6;case ARC,ARCN,ARCT->5;case CLOSEPATH,UCACHE->0;default->throw error("typecheck");};}
    private void userPathOperator(Opcode op,List<Double> args){
        if(args.size()!=pathArity(op))throw error("typecheck: user path operands");
        switch(op){
            case SETBBOX->state.graphics.setBounds(args.get(0),args.get(1),args.get(2),args.get(3));
            case MOVETO->state.graphics.move(args.get(0),args.get(1));
            case RMOVETO->state.graphics.relativeMove(args.get(0),args.get(1));
            case LINETO->state.graphics.line(args.get(0),args.get(1));
            case RLINETO->state.graphics.relativeLine(args.get(0),args.get(1));
            case CURVETO->state.graphics.curve(args.get(0),args.get(1),args.get(2),args.get(3),args.get(4),args.get(5));
            case RCURVETO->state.graphics.relativeCurve(args.get(0),args.get(1),args.get(2),args.get(3),args.get(4),args.get(5));
            case ARC,ARCN->state.graphics.arc(args.get(0),args.get(1),args.get(2),args.get(3),args.get(4),op==Opcode.ARCN,state.remaining);
            case ARCT->state.graphics.tangentArc(args.get(0),args.get(1),args.get(2),args.get(3),args.get(4));
            case CLOSEPATH->state.graphics.close();
            case UCACHE->{/* marker: path is eligible for caching, rendering remains identical */}
            default->throw error("typecheck: user path operator");
        }
    }
    // PLRM §4.6.4: round the translation in device space during construction only.
    // Both callers restore the caller's CTM on exit.
    private void userPathMatrix(){
        var m=state.toDevice(state.graphics.matrix());
        double x=Math.floor(m.e()+.5),y=Math.floor(m.f()+.5);
        if(PsNumbers.equal(m.e(),x)&&PsNumbers.equal(m.f(),y))return;
        var rounded=new GraphicsModel.Matrix(m.a(),m.b(),m.c(),m.d(),x,y);
        state.graphics.setMatrix(outer.rasterDevice==null||!state.graphics.hasPageDevice()?rounded:outer.rasterDevice.transform().inverse().concat(rounded));
    }
    private enum PathHeader {
        START, CACHE, POSITION, BODY;
        boolean complete(){return this==POSITION||this==BODY;}
        PathHeader accept(Opcode op){
            if(this==START&&op==Opcode.UCACHE)return CACHE;
            if((this==START||this==CACHE)&&op==Opcode.SETBBOX)return POSITION;
            if(this==POSITION&&(op==Opcode.MOVETO||op==Opcode.ARC||op==Opcode.ARCN))return BODY;
            if(this==BODY&&op!=Opcode.UCACHE&&op!=Opcode.SETBBOX)return BODY;
            throw error("typecheck: user path header");
        }
    }
    void parseUserPath(Object value){
        userPathMatrix();
        PathHeader header=PathHeader.START;
        state.readable(value);List<?> list=value instanceof Procedure p?p.body():value instanceof List<?> a?a:null;if(list==null)throw error("typecheck: user path");
        if(encoded(list)){
            double[] nums=state.numericSequence(list.getFirst(),1);
            String codes=state.textOperand(list.getLast());
            Opcode[] opcodes={Opcode.SETBBOX,Opcode.MOVETO,Opcode.RMOVETO,Opcode.LINETO,Opcode.RLINETO,
                    Opcode.CURVETO,Opcode.RCURVETO,Opcode.ARC,Opcode.ARCN,Opcode.ARCT,Opcode.CLOSEPATH,Opcode.UCACHE};
            int numeric=0,repeat=0;
            var args=new ArrayList<Double>(6);
            for(int at=0;at<codes.length();at++){
                state.tick();
                int code=codes.charAt(at);
                if(code>=32){
                    if(repeat!=0||code==32)throw error("typecheck: user path repeat");
                    repeat=code-32;
                    continue;
                }
                if(code>=opcodes.length)throw error("typecheck: user path code");
                var op=opcodes[code];
                for(int i=0;i<Math.max(1,repeat);i++){
                    state.tick();
                    header=header.accept(op);
                    int count=pathArity(op);
                    if(count>nums.length-numeric)throw error("typecheck: user path numbers");
                    args.clear();
                    for(int j=0;j<count;j++)args.add(nums[numeric++]);
                    userPathOperator(op,args);
                }
                repeat=0;
            }
            if(!header.complete()||numeric!=nums.length||repeat!=0)
                throw error("typecheck: user path numbers");
            return;
        }
        var args=new ArrayList<Double>(6);
        for(Object item:list){
            state.tick();
            if(PsNumbers.numeric(item)){
                if(args.size()>=6)throw error("typecheck: user path operands");
                args.add(number(item));
            }else{
                var op=pathOpcode(item);
                header=header.accept(op);
                userPathOperator(op,args);
                args.clear();
            }
        }
        if(!header.complete()||!args.isEmpty())throw error("typecheck: user path operands");
    }
    List<GraphicsModel.Segment> userPath(Object value){
        state.readable(value);var key=pathCacheKey(value);
        if(key!=null){var cached=userPathCache.get(key);if(cached!=null)return cached.segments();}
        var saved=state.graphics.snapshot();List<GraphicsModel.Segment> path;
        try{state.graphics.clear();parseUserPath(value);state.graphics.checkPathLimit(outer.limit);path=state.graphics.currentPath();}finally{state.graphics.apply(saved);}
        long bytes=64L+64L*path.size();
        if(key!=null){for(Object item:key.definition()){bytes+=item instanceof List<?> list?32L*list.size():item instanceof String str?2L*str.length():32;}}
        if(key!=null&&bytes<=userPathItem&&bytes<=userPathMax){trimPathCache((int)bytes);userPathCache.put(key,new CachedPath(List.copyOf(path),(int)bytes));userPathBytes+=(int)bytes;}
        return path;
    }
    private static void exportPoint(List<Object> values,GraphicsModel.Matrix matrix,GraphicsModel.Point point){
        var q=matrix.apply(point.x(),point.y());
        values.add(q.x());
        values.add(q.y());
    }
    Object exportUserPath(boolean cache){
        state.graphics.checkPathAccess();
        var path=state.graphics.normalizedPath();var bounds=state.graphics.userPathBounds(path);var m=state.graphics.inverseMatrix();var values=new ArrayList<Object>();
        if(cache)values.add(Opcode.UCACHE);
        for(double d:bounds)values.add(d);values.add(Opcode.SETBBOX);
        for(var segment:path){state.tick();switch(segment){
            case GraphicsModel.Move(var p)->{exportPoint(values,m,p);values.add(Opcode.MOVETO);}
            case GraphicsModel.Line(var p)->{exportPoint(values,m,p);values.add(Opcode.LINETO);}
            case GraphicsModel.Curve(var a,var b,var p)->{exportPoint(values,m,a);exportPoint(values,m,b);exportPoint(values,m,p);values.add(Opcode.CURVETO);}
            case GraphicsModel.Close ignored->values.add(Opcode.CLOSEPATH);
        }}
        if(values.size()>outer.limit)throw error("limitcheck: user path export");
        return state.allocated(new Procedure(values));
    }
    List<GraphicsModel.Segment> strokeOutline(List<GraphicsModel.Segment> path){
        var provider=outer.clipResolver==null?new PortablePathResolver():outer.clipResolver;
        return provider.strokeBoundary(new GraphicsModel.Drawing(path,GraphicsModel.Paint.STROKE,state.graphics.color(),state.graphics.width(),state.graphics.matrix(),state.graphics.miterLimit(),state.graphics.lineCap(),state.graphics.lineJoin(),state.graphics.dash(),state.graphics.dashOffset()),Math.min(outer.limit,4096));
    }
    private static List<GraphicsModel.Segment> box(double x0,double y0,double x1,double y1){
        return List.of(new GraphicsModel.Move(new GraphicsModel.Point(x0,y0)),
                new GraphicsModel.Line(new GraphicsModel.Point(x1,y0)),
                new GraphicsModel.Line(new GraphicsModel.Point(x1,y1)),
                new GraphicsModel.Line(new GraphicsModel.Point(x0,y1)),new GraphicsModel.Close());
    }

    private boolean hit(List<GraphicsModel.Segment> path,boolean evenOdd,Object region){
        var provider=outer.clipResolver==null?new PortablePathResolver():outer.clipResolver;
        int maximum=Math.min(outer.limit,4096);
        if(PsNumbers.numeric(region)){
            double y=number(region),x=state.stack.popNumber();
            var point=state.graphics.matrix().apply(x,y);
            if(outer.rasterDevice==null||!state.graphics.hasPageDevice())
                return PathHitTest.contains(path,point,evenOdd,state::tick);
            // The test addresses a device pixel. Deliberately ignore the current clip.
            var transform=outer.rasterDevice.transform();
            var device=transform.apply(point.x(),point.y());
            double left=Math.floor(device.x()),top=Math.floor(device.y());
            var inverse=transform.inverse();
            var a=inverse.apply(left,top+1);
            var b=inverse.apply(left+1,top);
            return !provider.resolve(new GraphicsModel.Clip(path,evenOdd,null),
                    box(a.x(),a.y(),b.x(),b.y()),maximum).isEmpty();
        }
        var other=userPath(region);
        if(other.isEmpty()||path.isEmpty())return false;
        // The query region always uses nonzero winding.
        var bounds=state.graphics.pageBounds(path);
        if(bounds[0]>=bounds[2]||bounds[1]>=bounds[3])return false;
        var both=new GraphicsModel.Clip(path,evenOdd,new GraphicsModel.Clip(other,false,null));
        return !provider.resolve(both,box(bounds[0],bounds[1],bounds[2],bounds[3]),maximum).isEmpty();
    }

    private record Stroke(List<GraphicsModel.Segment> path,GraphicsModel.Matrix pen){}
    private Stroke strokeOperands(){
        Object value=state.pop();
        GraphicsModel.Matrix pen=null;
        if((value instanceof List<?>||value instanceof Procedure)&&arrayItems(value).size()==6){
            state.readable(value);
            if(arrayItems(value).stream().allMatch(PsNumbers::numeric)){
                pen=state.matrix(value);
                value=state.pop();
            }
        }
        return new Stroke(userPath(value),pen);
    }
    private List<GraphicsModel.Segment> outline(Stroke stroke){
        if(stroke.pen()==null)return strokeOutline(stroke.path());
        var original=state.graphics.matrix();
        try{
            state.graphics.concat(stroke.pen());
            return strokeOutline(stroke.path());
        }finally{state.graphics.setMatrix(original);}
    }
    private void paint(Opcode opcode,int depth){
        var input=opcode==Opcode.USTROKE?strokeOperands():new Stroke(userPath(state.pop()),null);
        var saved=state.graphics.snapshot();
        try{
            state.graphics.clear();
            state.graphics.replacePath(input.path());
            if(input.pen()!=null)state.graphics.concat(input.pen());
            var paint=switch(opcode){
                case USTROKE -> GraphicsModel.Paint.STROKE;
                case UEOFILL -> GraphicsModel.Paint.EVEN_ODD_FILL;
                default -> GraphicsModel.Paint.FILL;
            };
            state.paintCurrent(paint,depth);
        }finally{state.graphics.apply(saved);}
    }

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case SETBBOX -> {double y1=state.stack.popNumber(),x1=state.stack.popNumber(),y0=state.stack.popNumber(),x0=state.stack.popNumber();state.graphics.setBounds(x0,y0,x1,y1);}
            case UCACHE -> { /* optional caching hint; no cached geometry required */ }
            case UPATH -> state.push(exportUserPath(bool(state.pop())));
            case UAPPEND -> {
                var saved=state.graphics.snapshot();
                try {
                    state.graphics.beginAppend();
                    parseUserPath(state.pop());
                    state.graphics.checkPathLimit(outer.limit);
                    state.graphics.endAppend(saved);
                    state.graphics.setMatrix(saved.matrix());
                } catch(IllegalArgumentException ex) {
                    state.graphics.apply(saved);
                    throw ex;
                }
            }
            case UFILL,UEOFILL,USTROKE -> paint(opcode,depth);
            case USTROKEPATH -> {
                var outline=outline(strokeOperands());
                state.graphics.clear();
                state.graphics.replacePath(outline);
            }
            case INFILL,INEOFILL,INSTROKE -> {
                Object region=state.pop();
                var path=state.graphics.currentPath();
                if(opcode==Opcode.INSTROKE)path=strokeOutline(path);
                state.push(hit(path,opcode==Opcode.INEOFILL,region));
            }
            case INUFILL,INUEOFILL,INUSTROKE -> {
                // Only the pen sees the optional matrix. Classify the query in the original CTM.
                var path=opcode==Opcode.INUSTROKE?outline(strokeOperands()):userPath(state.pop());
                state.push(hit(path,opcode==Opcode.INUEOFILL,state.pop()));
            }
            case UCACHESTATUS -> {state.push(Mark.ARRAY);for(double v:new double[]{userPathBytes,userPathMax,userPathCache.size(),256,userPathItem})state.push(v);}
            case SETUCACHEPARAMS -> setCacheParams();
            default -> throw new AssertionError(opcode);
        }
    }
}
