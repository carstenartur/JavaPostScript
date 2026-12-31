package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.State;
import java.util.List;
import static io.github.carstenartur.postscript.Interpreter.error;

/** Validate the type 1 CRD pipeline before changing graphics state (PLRM Table 7.1). */
final class RenderingDictionary {
    private RenderingDictionary(){}

    static void validatePipeline(State state,Dictionary d){
        boolean table=d.containsKey("RenderTable");
        for(String stage:List.of("PQR","LMN","ABC")){
            String matrixKey="Matrix"+stage;
            // The inverse of MatrixPQR is needed only for differing reference points.
            if(d.containsKey(matrixKey))state.numberArray(d.get(matrixKey),9);
            String rangeKey="Range"+stage;
            if(d.containsKey(rangeKey)){
                var range=state.numberArray(d.get(rangeKey),6);
                for(int i=0;i<range.length;i+=2){
                    double low=range[i],high=range[i+1];
                    if(low>high)throw error("rangecheck: "+rangeKey);
                    if(stage.equals("ABC")&&(table?low>=high:low<0||high>1))throw error("rangecheck: RangeABC");
                }
            }
        }
        for(String key:List.of("EncodeABC","EncodeLMN")){
            if(!d.containsKey(key))continue;
            var curves=array(state,d.get(key));
            if(curves.size()!=3)throw error("rangecheck: "+key);
            for(Object curve:curves)state.controlProcedure(curve);
        }
        if(table)validateTable(state,array(state,d.get("RenderTable")));
    }

    private static List<?> array(State state,Object object){
        if(!(object instanceof List<?> values))throw error("typecheck");
        state.readable(values);
        return values;
    }

    private static void validateTable(State state,List<?> table){
        if(table.size()<5)throw error("rangecheck: RenderTable");
        int a=state.parameterInt(table.get(0),1,65535);
        int b=state.parameterInt(table.get(1),1,65535);
        int c=state.parameterInt(table.get(2),1,65535);
        var rows=array(state,table.get(3));
        int channels=state.parameterInt(table.get(4),3,4);
        if(table.size()!=5+channels||rows.size()!=a)throw error("rangecheck: RenderTable dimensions");
        for(Object row:rows){
            state.tick();
            if(state.readableStringSize(row)!=(long)b*c*channels)throw error("rangecheck: RenderTable row");
        }
        for(int i=5;i<table.size();i++)state.controlProcedure(table.get(i));
    }
}
