package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Device requests, activation boundaries and page output (PLRM §6.2). */
final class PageOperators {
    private final State state;
    private final Interpreter outer;

    PageOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    private int outputCopies(){
        if(state.graphics.device().copies()!=0)return state.graphics.device().copies();
        Object value=state.lookup("#copies");
        if(!(value instanceof Number n)||n.doubleValue()<1||Double.compare(n.doubleValue(),Math.rint(n.doubleValue()))!=0)return 1;
        return state.parameterInt(value,1,100);
    }
    // PLRM §6.2.6. A page count belongs to a device activation, not to
    // the graphics stack or to the number of copies physically emitted.
    private int pageCount;
    private boolean inPageProcedure;
    private Procedure defaultInstall,defaultBeginPage,defaultEndPage;

    private void pageOperationAllowed(){
        if(state.textOperators.buildingGlyph()||state.patterns.paintingPattern)throw error("invalidaccess");
        if(inPageProcedure)throw error("undefined");
    }
    private void pageProcedure(Procedure procedure,int depth){
        inPageProcedure=true;
        try{state.runProcedure(procedure,depth+1);}
        finally{inPageProcedure=false;}
    }
    private void beginPage(int depth){
        var begin=state.graphics.device().beginPage();
        if(begin!=null){
            state.push(pageCount);
            pageProcedure(begin,depth);
        }
    }
    private boolean endPage(int reason,int depth){
        var end=state.graphics.device().endPage();
        if(end==null)return reason!=2;
        state.push(pageCount);
        state.push(reason);
        pageProcedure(end,depth);
        return bool(state.pop());
    }
    private void outputPage(boolean copy,int depth){
        pageOperationAllowed();
        if(!state.graphics.hasPageDevice())return;
        boolean legacyCopy=copy&&outer.languageLevel.number()<3;
        if(endPage(legacyCopy?1:0,depth)){
            state.graphics.emitCopies(outputCopies());
            state.graphics.resetTrapZones();
            if(!copy||outer.copyPageMode==CopyPageMode.ERASE_LEVEL_3)state.graphics.erasePage();
        }
        if(!copy)state.graphics.initGraphics();
        if(!legacyCopy)pageCount++;
        beginPage(depth);
        state.graphics.pageBoundary();
    }
    private void deactivatePage(int depth){
        if(endPage(2,depth))state.graphics.emitCopies(outputCopies());
    }
    void finishJob(){
        if(state.graphics.hasPageDevice())deactivatePage(0);
    }
    boolean deactivateFor(GraphicsState.Saved target,int depth){
        if(inPageProcedure&&target.device()!=state.graphics.device())throw error("undefined");
        if(target.nullDevice()||!state.graphics.hasPageDevice()||target.device()==state.graphics.device())return false;
        pageOperationAllowed();
        deactivatePage(depth);
        return true;
    }
    void reactivatePage(int depth){
        state.graphics.resetTrapZones();
        state.graphics.erasePage();
        pageCount=0;
        beginPage(depth);
        state.graphics.deviceActivated();
    }
    private Procedure pageParameter(Object value){
        var proc=procedure(value);
        if(state.noAccessObjects.contains(proc))throw error("invalidaccess");
        return proc;
    }
    // PLRM §6.2.7. Merge policy changes before handling the rest of the
    // request. This virtual device has no operator panel or physical trays.
    private PageDevice.Policies mergePolicies(PageDevice.Policies prior,Object value){
        if(!(value instanceof Dictionary changes))throw error("typecheck");
        state.readable(changes);
        var codes=new HashMap<String,Integer>();
        for(var entry:prior.codes().entrySet()){
            state.tick();
            codes.put(entry.getKey(),entry.getValue());
        }
        var report=prior.report();
        for(var entry:changes.entrySet()){
            state.tick();
            String key=encodedName(entry.getKey());
            if(key.equals("PolicyReport"))report=pageParameter(entry.getValue());
            else{
                int max=key.equals("PageSize")?(outer.languageLevel.number()==3?7:6):2;
                codes.put(key,state.parameterInt(entry.getValue(),0,max));
            }
        }
        if(codes.size()>65534)throw error("limitcheck: page policies");
        return new PageDevice.Policies(codes,report);
    }
    private Dictionary policySnapshot(PageDevice.Policies policies){
        var d=state.allocated(new Dictionary());
        for(var entry:policies.codes().entrySet()){
            state.tick();
            d.put(entry.getKey(),entry.getValue().doubleValue());
        }
        d.put("PolicyReport",policies.report()==null?defaultBeginPage:policies.report());
        state.makeReadonly(d);
        return d;
    }
    private double resolution(){
        return outer.rasterDevice==null?72d:72d*outer.rasterDevice.pixelsPerPoint();
    }

    static final String OUTPUT_NAME="JavaPostScript";
    private Dictionary capabilities;

    private PsArray constantArray(Object... entries){
        var result=new PsArray(entries);
        state.globalObjects.add(result);
        state.makeReadonly(result);
        return result;
    }

    // Table 6.16 describes the host, independent of the current selection.
    Dictionary outputDevice(){
        if(capabilities==null){
            var device=new Dictionary();
            double min=Double.MIN_VALUE,max=GraphicsModel.PageSize.MAX_POINTS;
            device.put("PageSize",constantArray(constantArray(min,min,max,max)));
            device.put("HWResolution",constantArray(constantArray(resolution(),resolution())));
            device.readOnly=true;
            state.globalObjects.add(device);
            capabilities=device;
        }
        return capabilities;
    }

    private boolean matchesResolution(double requested){
        // Allow rounding when the host converts points to pixels and back.
        double actual=resolution();
        return Math.abs(requested-actual)<=4*Math.ulp(actual);
    }

    private static void unsupported(String key,PageDevice.Policies policies,Dictionary ignored){
        if(policies.action(key)!=1)throw error("configurationerror: unsupported page device key: "+key);
        ignored.put(key,1d);
    }

    private PageDevice pageRequest(Dictionary request,Dictionary ignored){
        state.readable(request);
        var prior=state.graphics.hasPageDevice()?state.graphics.device():PageDevice.DEFAULT;
        var policies=prior.policies();
        if(request.containsKey("Policies")){
            try{policies=mergePolicies(policies,request.get("Policies"));}
            catch(IllegalArgumentException ex){throw new ParameterError("Policies",ex);}
        }
        var size=prior.media();
        int copies=prior.copies(),orientation=prior.orientation();
        Boolean duplex=prior.duplex();
        boolean tumble=prior.tumble();
        var offset=prior.offset();
        var margins=prior.margins();
        var box=prior.imagingBox();
        var name=prior.name();
        var install=prior.install();
        var begin=prior.beginPage();
        var end=prior.endPage();
        for(var entry:request.entrySet()){
            state.tick();
            String key=encodedName(entry.getKey());
            Object value=entry.getValue();
            try{
                switch(key){
                    case "Install" -> install=pageParameter(value);
                    case "BeginPage" -> begin=pageParameter(value);
                    case "EndPage" -> end=pageParameter(value);
                    case "PageSize" -> {
                        var v=state.numberArray(value,2);
                        size=new GraphicsModel.PageSize(v[0],v[1]);
                    }
                    case "NumCopies" -> copies=value==NullValue.INSTANCE?0:state.parameterInt(value,1,100);
                    case "Orientation" -> orientation=state.parameterInt(value,0,3);
                    case "Duplex" -> duplex=bool(value);
                    case "Tumble" -> tumble=bool(value);
                    case "PageOffset" -> {
                        var pair=state.numberArray(value,2);
                        offset=new GraphicsModel.Point(pair[0],pair[1]);
                    }
                    case "Margins" -> {
                        var pair=state.numberArray(value,2);
                        margins=new GraphicsModel.Point(pair[0],pair[1]);
                    }
                    case "PageDeviceName" -> name=value==NullValue.INSTANCE?null:new Name(state.dictionaryKey(value));
                    case "OutputDevice" -> {
                        if(outer.languageLevel.number()<3||!OUTPUT_NAME.equals(state.dictionaryKey(value)))
                            unsupported(key,policies,ignored);
                    }
                    // The host chooses the actual raster resolution and printable viewport.
                    case "HWResolution" -> {
                        var dpi=state.numberArray(value,2);
                        if(dpi[0]<=0||dpi[1]<=0)throw error("rangecheck");
                        if(outer.languageLevel!=LanguageLevel.COMPATIBILITY&&
                                (!matchesResolution(dpi[0])||!matchesResolution(dpi[1])))unsupported(key,policies,ignored);
                    }
                    case "ImagingBBox" -> {
                        if(value==NullValue.INSTANCE)box=null;
                        else {
                            var v=state.numberArray(value,4);
                            box=new PageDevice.ImagingBox(v[0],v[1],v[2],v[3]);
                        }
                    }
                    case "Policies" -> { /* merged above */ }
                    default -> {
                        // Reject by default. Ignoring an unknown request never
                        // installs the key or grants a capability to the job.
                        unsupported(key,policies,ignored);
                    }
                }
            }catch(IllegalArgumentException ex){throw new ParameterError(key,ex);}
        }
        return new PageDevice(size,copies,orientation,duplex,tumble,offset,name,install,begin,end,null,policies,margins,box,List.of());
    }
    private void setPageDevice(int depth){
        pageOperationAllowed();
        if(!(state.pop() instanceof Dictionary request))throw error("typecheck");
        var ignored=new Dictionary();
        var next=pageRequest(request,ignored);
        if(state.graphics.hasPageDevice())deactivatePage(depth);
        state.graphics.pageDevice(next);
        if(next.install()!=null){
            pageProcedure(next.install(),depth);
            state.graphics.installedMatrix();
        }
        state.graphics.erasePage();
        state.graphics.initGraphics();
        pageCount=0;
        beginPage(depth);
        state.graphics.deviceActivated();
        if(!ignored.isEmpty()&&next.policies().report()!=null){
            // PolicyReport runs after BeginPage and may call setpagedevice.
            state.push(state.allocated(ignored));
            state.runProcedure(next.policies().report(),depth+1);
        }
    }
    // A snapshot keeps the device, including its policy callback, alive.
    // Apply the same VM boundary to gstate and currentpagedevice.
    boolean canStoreGlobally(PageDevice device){
        return state.canStoreGlobally(device.install())&&state.canStoreGlobally(device.beginPage())&&
                state.canStoreGlobally(device.endPage())&&state.canStoreGlobally(device.policies().report());
    }

    private Dictionary currentPageDevice(){
        var device=state.graphics.device();
        boolean shared=state.globalAllocation;
        if(!canStoreGlobally(device))state.allocationMode(false);
        try{
            var d=state.allocated(new Dictionary());
            if(state.graphics.hasPageDevice()&&!state.textOperators.buildingGlyph()){
                if(defaultInstall==null){
                    defaultInstall=state.builtInProcedure();
                    defaultBeginPage=state.builtInProcedure(Opcode.POP);
                    defaultEndPage=state.builtInProcedure(Opcode.EXCH,Opcode.POP,2d,Opcode.NE);
                }
                d.put("Policies",policySnapshot(device.policies()));
                d.put("Install",device.install()==null?defaultInstall:device.install());
                d.put("BeginPage",device.beginPage()==null?defaultBeginPage:device.beginPage());
                d.put("EndPage",device.endPage()==null?defaultEndPage:device.endPage());
                if(device.name()!=null)d.put("PageDeviceName",device.name());
                if(outer.languageLevel.number()==3)d.put("OutputDevice",new Name(OUTPUT_NAME));
                var size=device.pageSize();
                d.put("PageSize",state.allocated(new PsArray(new Object[]{size.width(),size.height()})));
                d.put("NumCopies",device.copies()==0?NullValue.INSTANCE:(double)device.copies());
                d.put("Orientation",(double)device.orientation());
                var offset=device.offset();
                d.put("PageOffset",state.allocated(new PsArray(new Object[]{offset.x(),offset.y()})));
                var margins=device.margins();
                d.put("Margins",state.allocated(new PsArray(new Object[]{margins.x(),margins.y()})));
                d.put("HWResolution",state.allocated(new PsArray(new Object[]{resolution(),resolution()})));
                var box=device.imagingBox();
                d.put("ImagingBBox",box==null?NullValue.INSTANCE:state.allocated(new PsArray(
                        new Object[]{box.left(),box.bottom(),box.right(),box.top()})));
                d.put("Duplex",Boolean.TRUE.equals(device.duplex()));
                d.put("Tumble",device.tumble());
            }
            state.makeReadonly(d);
            return d;
        }finally{state.allocationMode(shared);}
    }

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case SHOWPAGE, COPYPAGE -> outputPage(opcode==Opcode.COPYPAGE,depth);
            case ERASEPAGE -> {
                if(state.textOperators.buildingGlyph()||state.patterns.paintingPattern)throw error("invalidaccess");
                if(state.graphics.hasPageDevice())state.graphics.erasePage();
            }
            case CURRENTPAGEDEVICE -> state.push(currentPageDevice());
            case SETPAGEDEVICE -> setPageDevice(depth);
            default -> throw new AssertionError(opcode);
        }
    }
}
