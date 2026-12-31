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
    private final FileHalftone files;
    private Screen initial;
    boolean accurateScreens;

    HalftoneOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
        this.files=new FileHalftone(state,outer.limit);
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
    private boolean accurate(Dictionary d){
        return d==null?accurateScreens:d.containsKey("AccurateScreens")&&bool(d.get("AccurateScreens"));
    }
    private ScreenPattern spot(Screen screen,Dictionary d,boolean accurate){
        double dpi=outer.rasterDevice==null?72:72*outer.rasterDevice.pixelsPerPoint();
        var cell=SpotScreen.quantize(screen,dpi,accurate);
        var result=accurate?ScreenPattern.deferred(()->cell.build(state,screen)):ScreenPattern.fixed(cell.build(state,screen));
        if(d!=null){
            if(d.containsKey("ActualFrequency"))state.putDictionary(d,"ActualFrequency",cell.frequency(dpi));
            if(d.containsKey("ActualAngle"))state.putDictionary(d,"ActualAngle",cell.angle());
        }
        return result;
    }
    private ScreenPattern spots(List<Screen> screens,Dictionary d){
        boolean precise=accurate(d);
        if(screens.size()==1)return spot(screens.getFirst(),d,precise);
        var plates=new LinkedHashMap<String,ScreenPattern>();
        plates.put("Cyan",spot(screens.get(0),null,precise));
        plates.put("Magenta",spot(screens.get(1),null,precise));
        plates.put("Yellow",spot(screens.get(2),null,precise));
        var base=spot(screens.get(3),null,precise);
        return ScreenPattern.combine(base,plates);
    }
    private ScreenPattern threshold(Dictionary d,String prefix){
        int w=state.parameterInt(required(d,prefix+"Width"),1,65535);
        int h=state.parameterInt(required(d,prefix+"Height"),1,65535);
        String data=state.textOperand(required(d,prefix+"Thresholds"));
        if((long)w*h!=data.length()||data.length()>outer.limit)throw error("rangecheck: threshold dimensions");
        return ScreenPattern.fixed(explicit()?Threshold.gray(w,h,data):new Threshold(w,h,data));
    }
    private boolean fileType(int type){
        return outer.languageLevel==LanguageLevel.LEVEL_3&&(type==6||type==10||type==16);
    }
    private FileHalftone.Installation component(Object value){
        if(!(value instanceof Dictionary d))throw error("typecheck");
        state.readable(d);
        int type=integer(required(d,"HalftoneType"));
        if(fileType(type))return files.install(d,type);
        if(type==3)return new FileHalftone.Installation(d,threshold(d,""));
        if(type!=1)throw error("rangecheck: halftone component");
        var s=channel(d,"");
        return new FileHalftone.Installation(d,explicit()?spot(s,d,accurate(d)):null);
    }
    private FileHalftone.Installation plates(Dictionary d,int type){
        Dictionary installed=d;
        var plates=new LinkedHashMap<String,ScreenPattern>();
        ScreenPattern base;
        if(type==4){
            base=threshold(d,"Gray");
            plates.put("Cyan",threshold(d,"Red"));
            plates.put("Magenta",threshold(d,"Green"));
            plates.put("Yellow",threshold(d,"Blue"));
        }else{
            Object original=required(d,"Default");
            var fallback=component(original);
            base=fallback.pattern();
            if(original!=fallback.dictionary()){
                installed=files.copy(d);
                installed.put("Default",fallback.dictionary());
            }
            // A spot callback can change the operand dictionary.
            for(Object key:new ArrayList<>(d.keySet())){
                state.tick();
                if(!(key instanceof String name)||!componentName(name))continue;
                Object value=d.get(name);
                var item=component(value);
                if(item.dictionary()!=value){
                    if(installed==d)installed=files.copy(d);
                    installed.put(name,item.dictionary());
                }
                plates.put(name,item.pattern());
            }
        }
        // Compatibility mode leaves procedure screens continuous tone.
        var pattern=base==null||plates.containsValue(null)?null:ScreenPattern.combine(base,plates);
        return new FileHalftone.Installation(installed,pattern);
    }
    private ToneMapping transfer(Object value){
        if(!(value instanceof Dictionary d))throw error("typecheck");
        state.readable(d);
        if(!d.containsKey("TransferFunction"))return null;
        return state.colors.tone(state.controlProcedure(d.get("TransferFunction")),false);
    }

    private static boolean componentName(String name){
        return switch(name){
            case "Default","HalftoneType","HalftoneName","Type" -> false;
            default -> true;
        };
    }
    private ToneMapping.ScreenTransfer overrides(Dictionary d,int type){
        if(!explicit())return null;
        var curves=new LinkedHashMap<String,ToneMapping>();
        ToneMapping fallback=null;
        if(type==5){
            fallback=transfer(required(d,"Default"));
            for(Object key:new ArrayList<>(d.keySet())){
                state.tick();
                if(key instanceof String name&&componentName(name))curves.put(name,transfer(d.get(name)));
            }
        }else if(type!=2&&type!=4)fallback=transfer(d);
        return new ToneMapping.ScreenTransfer(fallback,curves);
    }

    private void install(Dictionary d,List<Screen> screens,ScreenPattern threshold,ToneMapping.ScreenTransfer overrides){
        var color=state.graphics.colors();
        color.halftone=d;
        color.screens=List.copyOf(screens);
        color.screenPattern=threshold;
        color.screenTransfer(overrides);
    }
    private void setHalftone(Dictionary d){
        state.readable(d);
        int type=integer(required(d,"HalftoneType"));
        if(!fileType(type)&&(type<1||type>5))throw error("rangecheck: halftone type");
        if(outer.languageLevel==LanguageLevel.LEVEL_3&&d.containsKey("HalftoneName"))
            state.dictionaryKey(d.get("HalftoneName"));
        var screens=new ArrayList<Screen>();
        ScreenPattern threshold=null;
        switch(type){
            case 1 -> screens.add(channel(d,""));
            case 2 -> {for(String prefix:CHANNELS)screens.add(channel(d,prefix));}
            case 3 -> threshold=threshold(d,"");
            case 4,5,6,10,16 -> {
                var installed=type<=5?plates(d,type):files.install(d,type);
                d=installed.dictionary();
                threshold=installed.pattern();
            }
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
        install(null,screens,explicit()?spots(screens,null):null,
                explicit()?new ToneMapping.ScreenTransfer(null,java.util.Map.of()):null);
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
