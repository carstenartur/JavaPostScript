package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsModel.Threshold;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import static io.github.carstenartur.postscript.Interpreter.error;

/**
 * An installed screen shared across graphics-state copies. Only the resolved
 * threshold data is retained in the page, never a PostScript callback.
 *
 * PLRM §§7.4.4–7.4.6 describe spot functions, threshold arrays and component screens. The
 * deferred form computes a reusable threshold on first demand.
 */
final class ScreenPattern {
    private Supplier<Threshold> build;
    private Threshold value;
    private boolean sampling;

    private ScreenPattern(Supplier<Threshold> build,Threshold value){
        this.build=build;
        this.value=value;
    }
    static ScreenPattern fixed(Threshold value){return new ScreenPattern(null,value);}
    static ScreenPattern deferred(Supplier<Threshold> build){return new ScreenPattern(build,null);}

    static ScreenPattern combine(ScreenPattern base,Map<String,ScreenPattern> plates){
        return deferred(()->{
            var fallback=base.resolve();
            var components=new LinkedHashMap<String,Threshold>();
            for(var entry:plates.entrySet())components.put(entry.getKey(),entry.getValue().resolve());
            return new Threshold(fallback.width(),fallback.height(),fallback.values(),components,fallback.grayLevels());
        });
    }

    Threshold resolve(){
        if(build==null)return value;
        if(sampling)throw error("undefinedresult: recursive spot function");
        sampling=true;
        try{
            value=build.get();
            build=null;
            return value;
        }finally{
            sampling=false;
        }
    }
}
