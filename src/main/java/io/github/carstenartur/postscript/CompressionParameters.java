package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Dictionary;
import static io.github.carstenartur.postscript.Interpreter.*;

/** PLRM §3.13, Tables 3.17–3.20. Both sides of a predictor must interpret the same row. */
final class CompressionParameters {
    private CompressionParameters(){}

    static DecodeFilter.Options read(LanguageLevel level,Dictionary params,boolean lzw,boolean encoding){
        int unit=lzw?integer(params.getOrDefault("UnitLength",8d)):8;
        boolean low=lzw&&bool(params.getOrDefault("LowBitFirst",false));
        if((encoding||level==LanguageLevel.LEVEL_2)&&(unit!=8||low))
            throw error("rangecheck: LZW packing");
        int early=lzw?integer(params.getOrDefault("EarlyChange",1d)):1;
        int predictor=integer(params.getOrDefault("Predictor",1d));
        if(level==LanguageLevel.LEVEL_2&&predictor>=10)
            throw error("rangecheck: PNG prediction requires Level 3");

        // Explicit language profiles use row parameters only for an active
        // predictor. Preserve the legacy profile's unconditional validation.
        boolean row=predictor!=1||level==LanguageLevel.COMPATIBILITY;
        int colors=row?integer(params.getOrDefault("Colors",1d)):1;
        int bits=row?integer(params.getOrDefault("BitsPerComponent",8d)):8;
        int columns=row?integer(params.getOrDefault("Columns",1d)):1;
        if((encoding||level!=LanguageLevel.COMPATIBILITY)&&bits>8)
            throw error("rangecheck: predictor component size");
        return new DecodeFilter.Options(early,predictor,colors,bits,columns,-1,unit,low);
    }
}
