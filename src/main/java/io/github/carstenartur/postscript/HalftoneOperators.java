package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsModel.Threshold;
import io.github.carstenartur.postscript.GraphicsState.ColorSetup.Screen;
import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.Opcode;
import io.github.carstenartur.postscript.Interpreter.State;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

import static io.github.carstenartur.postscript.Interpreter.*;
import static io.github.carstenartur.postscript.Interpreter.State.*;

/** PLRM §§7.4 and 8.2. Keep the installation form for the three query operators. */
final class HalftoneOperators {
    private static final List<String> CHANNELS=List.of("Red","Green","Blue","Gray");
    private final State state;
    private final Interpreter outer;
    private Screen initial;

    HalftoneOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    private boolean explicit(){return outer.languageLevel!=LanguageLevel.COMPATIBILITY;}
    private static Object required(Dictionary d,String key){
        if(!d.containsKey(key))throw error("undefined: "+key);
        return d.get(key);
    }
    private Screen screen(Object frequency,Object angle,Object spot){
        double f=number(frequency),a=number(angle);
        if(f<=0||!Double.isFinite(a))throw error("rangecheck: screen");
        return new Screen(f,a,state.controlProcedure(spot));
    }
    private Screen channel(Dictionary d,String prefix){
        return screen(required(d,prefix+"Frequency"),required(d,prefix+"Angle"),required(d,prefix+"SpotFunction"));
    }
    private void compatibilitySample(Screen screen){
        // Resolve ties inside the half-open cell. Retain the procedure for query and replay.
        double scale=outer.rasterDevice==null?1:outer.rasterDevice.pixelsPerPoint();
        int side=Math.clamp(Math.round(72*scale/screen.frequency()),1,64);
        int depth=state.executionFrames.size();
        for(int y=0;y<side;y++)for(int x=0;x<side;x++){
            state.tick();
            int before=state.stack.size();
            state.push(2d*x/side-1+0.0005);
            state.push(1-2d*y/side-0.001);
            state.runProcedure(screen.spot(),depth+1);
            if(state.stack.size()!=before+1)throw error("rangecheck: spot function");
            state.stack.popNumber();
        }
    }
    private Threshold spot(Screen screen,Dictionary d){
        double dpi=outer.rasterDevice==null?72:72*outer.rasterDevice.pixelsPerPoint();
        var cell=SpotScreen.quantize(screen,dpi);
        if(d!=null&&d.containsKey("AccurateScreens"))bool(d.get("AccurateScreens"));
        var result=cell.build(state,screen);
        if(d!=null){
            if(d.containsKey("ActualFrequency"))state.putDictionary(d,"ActualFrequency",cell.frequency(dpi));
            if(d.containsKey("ActualAngle"))state.putDictionary(d,"ActualAngle",cell.angle());
        }
        return result;
    }
    private Threshold spots(List<Screen> screens,Dictionary d){
        if(screens.size()==1)return spot(screens.getFirst(),d);
        var plates=new LinkedHashMap<String,Threshold>();
        plates.put("Cyan",spot(screens.get(0),null));
        plates.put("Magenta",spot(screens.get(1),null));
        plates.put("Yellow",spot(screens.get(2),null));
        var base=spot(screens.get(3),null);
        return new Threshold(base.width(),base.height(),base.values(),plates);
    }
    private Threshold threshold(Dictionary d,String prefix){
        int w=state.parameterInt(required(d,prefix+"Width"),1,65535);
        int h=state.parameterInt(required(d,prefix+"Height"),1,65535);
        String data=state.textOperand(required(d,prefix+"Thresholds"));
        if((long)w*h!=data.length()||data.length()>outer.limit)throw error("rangecheck: threshold dimensions");
        return new Threshold(w,h,data);
    }
    private Threshold component(Object value){
        if(!(value instanceof Dictionary d))throw error("typecheck");
        state.readable(d);
        int type=integer(required(d,"HalftoneType"));
        if(type==3)return threshold(d,"");
        if(type!=1)throw error("rangecheck: halftone component");
        var s=channel(d,"");
        return explicit()?spot(s,d):null;
    }
    private Threshold plates(Dictionary d,int type){
        var plates=new LinkedHashMap<String,Threshold>();
        Threshold base;
        if(type==4){
            base=threshold(d,"Gray");
            plates.put("Cyan",threshold(d,"Red"));
            plates.put("Magenta",threshold(d,"Green"));
            plates.put("Yellow",threshold(d,"Blue"));
        }else{
            base=component(required(d,"Default"));
            // A spot callback can change the operand dictionary.
            for(Object key:new ArrayList<>(d.keySet())){
                state.tick();
                if(!(key instanceof String name)||name.equals("Default")||name.equals("HalftoneType")
                        ||name.equals("HalftoneName")||name.equals("Type"))continue;
                Object value=d.get(name);
                plates.put(name,component(value));
                // The preview samples RGB and Gray in overrides(). Validate
                // every supplied native or spot curve on installation too.
                if(explicit()&&!CHANNELS.contains(name))transfer(value);
            }
        }
        // Compatibility mode leaves procedure screens continuous tone.
        if(base==null||plates.containsValue(null))return null;
        return new Threshold(base.width(),base.height(),base.values(),plates);
    }
    private ToneMapping transfer(Object value){
        if(!(value instanceof Dictionary d))throw error("typecheck");
        state.readable(d);
        if(!d.containsKey("TransferFunction"))return null;
        return state.colors.tone(state.controlProcedure(d.get("TransferFunction")),false);
    }

    // Types 2 and 4 have no TransferFunction. In a type 5 composite, a
    // named screen replaces Default even when it has no override itself.
    private ToneMapping.ScreenTransfer overrides(Dictionary d,int type){
        if(!explicit()||type==2||type==4)return null;
        if(type!=5){
            var curve=transfer(d);
            return curve==null?null:new ToneMapping.ScreenTransfer(curve,curve,curve,curve);
        }
        var fallback=transfer(required(d,"Default"));
        var curves=new ToneMapping[4];
        for(int i=0;i<curves.length;i++){
            String name=CHANNELS.get(i);
            curves[i]=d.containsKey(name)?transfer(d.get(name)):fallback;
        }
        return new ToneMapping.ScreenTransfer(curves[0],curves[1],curves[2],curves[3]);
    }

    private void install(Dictionary d,List<Screen> screens,Threshold threshold,ToneMapping.ScreenTransfer overrides){
        var color=state.graphics.colors();
        color.halftone=d;
        color.screens=List.copyOf(screens);
        color.threshold=threshold;
        color.screenTransfer(overrides);
    }
    private void setHalftone(Dictionary d){
        state.readable(d);
        int type=state.parameterInt(required(d,"HalftoneType"),1,5);
        if(outer.languageLevel==LanguageLevel.LEVEL_3&&d.containsKey("HalftoneName"))
            state.dictionaryKey(d.get("HalftoneName"));
        var screens=new ArrayList<Screen>();
        Threshold threshold=null;
        switch(type){
            case 1 -> screens.add(channel(d,""));
            case 2 -> {for(String prefix:CHANNELS)screens.add(channel(d,prefix));}
            case 3 -> threshold=threshold(d,"");
            case 4,5 -> threshold=plates(d,type);
            default -> throw new AssertionError(type);
        }
        if(explicit()&&!screens.isEmpty())threshold=spots(screens,d);
        install(d,screens,threshold,overrides(d,type));
    }
    private void setScreen(boolean four){
        Object spot=state.pop(),angle=state.pop(),frequency=state.pop();
        if(spot instanceof Dictionary d&&outer.languageLevel!=LanguageLevel.LEVEL_1){
            if(four)for(int i=0;i<9;i++)state.pop();
            state.readable(d);
            if(integer(required(d,"HalftoneType"))==1){
                var s=screen(frequency,angle,required(d,"SpotFunction"));
                var target=d;
                if(!state.isWritable(d)){
                    target=state.allocatedLocal(new Dictionary(d.size()+2));
                    for(var entry:d.entrySet()){state.tick();target.put(entry.getKey(),entry.getValue());}
                }
                state.putDictionary(target,"Frequency",s.frequency());
                state.putDictionary(target,"Angle",s.angle());
                d=target;
            }
            setHalftone(d);
            return;
        }
        var screens=new ArrayList<Screen>();
        screens.add(screen(frequency,angle,spot));
        if(four){
            for(int i=0;i<3;i++){
                spot=state.pop();angle=state.pop();frequency=state.pop();
                screens.add(screen(frequency,angle,spot));
            }
            Collections.reverse(screens);
        }
        if(!explicit()&&!four)compatibilitySample(screens.getFirst());
        install(null,screens,explicit()?spots(screens,null):null,null);
    }
    private List<Screen> screens(){
        var selected=state.graphics.colors().screens;
        if(!selected.isEmpty())return selected;
        if(initial==null)initial=new Screen(60,0,state.builtInProcedure(Opcode.POP,Opcode.POP,0d));
        return List.of(initial);
    }
    private Dictionary halftone(){
        if(state.graphics.colors().halftone instanceof Dictionary d)return d;
        var screens=screens();
        var result=state.allocatedLocal(new Dictionary(1+3*screens.size()));
        result.put("HalftoneType",screens.size()==1?1d:2d);
        for(int i=0;i<screens.size();i++){
            String prefix=screens.size()==1?"":CHANNELS.get(i);
            var s=screens.get(i);
            result.put(prefix+"Frequency",s.frequency());
            result.put(prefix+"Angle",s.angle());
            result.put(prefix+"SpotFunction",s.spot());
        }
        return result;
    }
    private void currentScreen(boolean four){
        var screens=screens();
        Object dictionary=state.graphics.colors().halftone;
        for(int i=four?0:3;i<4;i++){
            var s=screens.get(screens.size()==1?0:i);
            boolean fallback=dictionary!=null&&(four||screens.size()!=1);
            state.stack.pushReal(fallback?60:s.frequency());
            state.stack.pushReal(fallback?0:s.angle());
            state.push(dictionary==null?s.spot():dictionary);
        }
    }
    void execute(Opcode opcode){
        switch(opcode){
            case SETSCREEN,SETCOLORSCREEN -> {
                state.colors.checkColorChange();
                setScreen(opcode==Opcode.SETCOLORSCREEN);
            }
            case CURRENTSCREEN,CURRENTCOLORSCREEN -> currentScreen(opcode==Opcode.CURRENTCOLORSCREEN);
            case SETHALFTONE -> {
                state.colors.checkColorChange();
                if(!(state.pop() instanceof Dictionary d))throw error("typecheck");
                setHalftone(d);
            }
            case CURRENTHALFTONE -> state.push(halftone());
            default -> throw new AssertionError(opcode);
        }
    }
}
