package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.State;
import io.github.carstenartur.postscript.Interpreter.Dictionary;
import java.util.List;
import java.util.HashMap;
import static io.github.carstenartur.postscript.Interpreter.*;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/** Per-job trapping parameters and graphics-state overprint controls (PLRM §§4.8.5, 6.3). */
final class SeparationOperators {
    private final State state;

    SeparationOperators(State state){this.state=state;}

    private Dictionary trapping,trapSettings;
    Dictionary trappingProcedures(){
        if(trapping==null){
            trapping=new Dictionary();
            for(var op:Opcode.values())if(op.trappingOperator())trapping.put(op.text,op);
            trapping.readOnly=true;
            state.globalObjects.add(trapping);
        }
        return trapping;
    }
    private Dictionary trapParameters(){
        if(trapSettings==null){
            // Device defaults. Table 6.13 defines the types and ranges.
            trapSettings=new Dictionary();
            trapSettings.put("TrapSetName",NullValue.INSTANCE);
            trapSettings.put("Enabled",false);
            trapSettings.put("StepLimit",.1);
            trapSettings.put("TrapWidth",.25);
            trapSettings.put("TrapColorScaling",1d);
            trapSettings.put("BlackDensityLimit",1.6);
            trapSettings.put("BlackColorLimit",1d);
            trapSettings.put("BlackWidth",.5);
            trapSettings.put("SlidingTrapLimit",1d);
            trapSettings.put("ImageToObjectTrapping",false);
            trapSettings.put("ImageInternalTrapping",false);
            trapSettings.put("ImageTrapPlacement",new Name("Normal"));
            trapSettings.put("ImageResolution",300d);
            trapSettings.put("ColorantZoneDetails",new Dictionary());
        }
        return trapSettings;
    }
    private Dictionary trapDictionary(Object value){
        if(!(value instanceof Dictionary d))throw error("typecheck");
        state.readable(d);
        return d;
    }
    private Dictionary colorantZones(Object value){
        var source=trapDictionary(value);
        var zones=state.allocated(new Dictionary());
        for(var entry:source.entrySet()){
            state.tick();
            String key=encodedName(entry.getKey());
            if(!key.isEmpty()&&key.charAt(0)>255)throw error("typecheck");
            var channel=trapDictionary(entry.getValue());
            var copy=state.allocated(new Dictionary());
            // Only the two parameters of Table 6.15 can be overridden.
            for(String option:List.of("StepLimit","TrapColorScaling"))
                if(channel.containsKey(option))copy.put(option,trapValue(option,channel.get(option)));
            zones.put(key,copy);
        }
        return zones;
    }
    private Object trapValue(String key,Object value){
        if(value==NullValue.INSTANCE)return value;
        switch(key){
            case "TrapSetName" -> {
                if(!(value instanceof Name||value instanceof PsString||value instanceof String))throw error("typecheck");
            }
            case "Enabled","ImageToObjectTrapping","ImageInternalTrapping" -> bool(value);
            case "StepLimit","TrapWidth","BlackDensityLimit","BlackWidth" -> {
                if(number(value)<=0)throw error("rangecheck");
            }
            case "TrapColorScaling","BlackColorLimit","SlidingTrapLimit" -> {
                double n=number(value);
                if(n<0||n>1)throw error("rangecheck");
            }
            case "ImageTrapPlacement" -> {
                if(!(value instanceof Name name))throw error("typecheck");
                switch(name.text()){
                    case "Normal","Spread","Choke","Center" -> {}
                    default -> throw error("rangecheck");
                }
            }
            case "ImageResolution" -> integer(value);
            case "ColorantZoneDetails" -> {return colorantZones(value);}
            default -> throw new AssertionError(key);
        }
        return value;
    }
    private void setTrapParameters(){
        var request=trapDictionary(state.pop());
        var previous=trapParameters();
        boolean shared=state.globalAllocation;
        // Keep the private snapshot in restorable VM, including a complete
        // replacement of ColorantZoneDetails. Publish only after validation.
        state.allocationMode(false);
        try{
            var next=state.allocated(new Dictionary());
            next.putAll(previous);
            for(Object raw:previous.keySet()){
                state.tick();String key=encodedName(raw);
                if(request.containsKey(key))next.put(key,trapValue(key,request.get(key)));
            }
            if(state.undoLog.active())state.undoLog.record(()->trapSettings=previous);
            trapSettings=next;
        }finally{state.allocationMode(shared);}
    }
    private Dictionary currentTrapParameters(){
        var source=trapParameters();
        boolean shared=state.globalAllocation;
        // Keep string identity without introducing global-to-local links.
        if(!state.canStoreGlobally(source.get("TrapSetName")))state.allocationMode(false);
        try{
            var copy=state.allocated(new Dictionary());
            copy.putAll(source);
            Object details=source.get("ColorantZoneDetails");
            if(details!=NullValue.INSTANCE)copy.put("ColorantZoneDetails",colorantZones(details));
            return copy;
        }finally{state.allocationMode(shared);}
    }

    private static double setting(Dictionary source,String key,double fallback){
        Object value=source.get(key);
        return value==null||value==NullValue.INSTANCE?fallback:number(value);
    }

    private void zone(){
        var graphics=state.graphics;
        var path=graphics.normalizedPath();
        if(graphics.hasPageDevice()&&!path.isEmpty()){
            var settings=trapParameters();
            double step=setting(settings,"StepLimit",.1);
            double scale=setting(settings,"TrapColorScaling",1);
            var channels=new HashMap<String,TrapChannel>();
            if(settings.get("ColorantZoneDetails") instanceof Dictionary details){
                for(var entry:details.entrySet()){
                    state.tick();
                    var channel=(Dictionary)entry.getValue();
                    channels.put(encodedName(entry.getKey()),new TrapChannel(
                            setting(channel,"StepLimit",step),setting(channel,"TrapColorScaling",scale)));
                }
            }
            graphics.addTrapZone(new TrapZone(path,Boolean.TRUE.equals(settings.get("Enabled")),
                    setting(settings,"TrapWidth",.25),setting(settings,"BlackWidth",.5),
                    setting(settings,"BlackDensityLimit",1.6),setting(settings,"BlackColorLimit",1),
                    new TrapChannel(step,scale),channels));
        }
        graphics.clear();
    }

    void execute(Opcode opcode){
        switch(opcode){
            case SETOVERPRINT -> state.graphics.colors().overprint=bool(state.pop());
            case CURRENTOVERPRINT -> state.push(state.graphics.colors().overprint);
            case SETOVERPRINTMODE -> state.graphics.colors().overprintMode=bool(state.pop());
            case CURRENTOVERPRINTMODE -> state.push(state.graphics.colors().overprintMode);
            case CURRENTTRAPPARAMS -> state.push(currentTrapParameters());
            case SETTRAPPARAMS -> setTrapParameters();
            case SETTRAPZONE -> zone();
            default -> throw new AssertionError(opcode);
        }
    }
}
