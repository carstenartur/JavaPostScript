package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.State;
import java.util.Arrays;
import java.util.List;
import static io.github.carstenartur.postscript.Interpreter.*;

/** PLRM §3.13, Table 3.22. Read and validate parameters while PS objects are accessible. */
final class DctParameters {
    private final State state;
    private final Interpreter outer;

    DctParameters(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    private double[] dctValues(Object sequence,int min,int max,boolean integers){
        state.readable(sequence);
        int length;
        if(sequence instanceof List<?> list)length=list.size();
        else if(sequence instanceof PsString bytes)length=bytes.length();
        else if(sequence instanceof String text)length=text.length();
        else throw error("typecheck");
        if(length<min||length>max)throw error("rangecheck: DCT table length");
        double[] values=new double[length];
        for(int i=0;i<length;i++){
            state.tick();
            if(sequence instanceof List<?> list)
                values[i]=integers?integer(list.get(i)):number(list.get(i));
            else if(sequence instanceof PsString bytes)values[i]=bytes.get(i);
            else values[i]=((String)sequence).charAt(i);
        }
        return values;
    }
    private int[] dctSampling(Dictionary params,String key,int colors){
        int[] factors=new int[colors];
        if(!params.containsKey(key)){
            Arrays.fill(factors,1);
            return factors;
        }
        double[] values=dctValues(params.get(key),colors,colors,true);
        for(int i=0;i<colors;i++){
            if(values[i]<1||values[i]>4)throw error("rangecheck: "+key);
            factors[i]=(int)values[i];
        }
        return factors;
    }
    private int[][] dctQuantization(Dictionary params,int colors){
        double factor=number(params.getOrDefault("QFactor",1d));
        if(factor<0||factor>1_000_000)throw error("rangecheck: QFactor");
        if(!params.containsKey("QuantTables")){
            var table=new int[64];
            Arrays.fill(table,Math.clamp(Math.round(8*factor),1,255));
            return new int[][]{table};
        }
        if(!(params.get("QuantTables") instanceof List<?> tables))throw error("typecheck");
        state.readable(tables);
        if(tables.size()!=colors)throw error("rangecheck: QuantTables");
        int[][] result=new int[colors][64];
        for(int c=0;c<colors;c++){
            double[] values=dctValues(tables.get(c),64,64,false);
            for(int i=0;i<64;i++)result[c][i]=Math.clamp(Math.round(values[i]*factor),1,255);
        }
        return result;
    }
    private int[][] dctHuffman(Dictionary params,int colors){
        if(!params.containsKey("HuffTables"))return new int[0][];
        if(!(params.get("HuffTables") instanceof List<?> tables))throw error("typecheck");
        state.readable(tables);
        if(tables.size()<colors*2)throw error("rangecheck: HuffTables");
        int[][] result=new int[2*colors][];
        for(int c=0;c<result.length;c++){
            double[] values=dctValues(tables.get(c),17,272,false);
            result[c]=new int[values.length];
            for(int i=0;i<values.length;i++){
                if(!PsNumbers.integral(values[i])||values[i]<0||values[i]>255)
                    throw error("rangecheck: HuffTables");
                result[c][i]=(int)values[i];
            }
        }
        return result;
    }
    EncodeFilter.Factory encoder(Dictionary params){
        if(params==null)throw error("typecheck: DCTEncode dictionary");
        int width=state.parameterInt(params.get("Columns"),1,65535);
        int height=state.parameterInt(params.get("Rows"),1,65535);
        int colors=state.parameterInt(params.get("Colors"),1,4);
        int transform=state.parameterInt(params.getOrDefault("ColorTransform",colors==3?1d:0d),0,1);
        long pixels=(long)width*height;
        if(pixels>outer.maxImagePixels||pixels*colors>outer.maxImageSamples)throw error("limitcheck: DCT image");
        int[] h=dctSampling(params,"HSamples",colors),v=dctSampling(params,"VSamples",colors);
        int units=0;
        for(int c=0;c<colors;c++)units+=h[c]*v[c];
        if(units>10)throw error("rangecheck: DCT sampling");
        if(colors==1)h[0]=v[0]=1;
        var quant=dctQuantization(params,colors);
        var codes=dctHuffman(params,colors);
        int band=DctEncoder.bandSize(width,height,v);
        if(band>state.remaining)throw error("limitcheck: DCT band");
        state.remaining-=band;
        return output->new DctEncoder(output,state::tick,width,height,transform,h,v,quant,codes);
    }

    private int components(Dictionary params){
        if(params.containsKey("Colors"))return state.parameterInt(params.get("Colors"),1,4);
        for(String key:List.of("QuantTables","HSamples","VSamples","HuffTables")){
            if(!params.containsKey(key))continue;
            Object entries=params.get(key);
            state.readable(entries);
            int length;
            if(entries instanceof List<?> array)length=array.size();
            else if(entries instanceof PsString bytes)length=bytes.length();
            else if(entries instanceof String text)length=text.length();
            else throw error("typecheck");
            if(key.equals("HuffTables"))length/=2;
            if(length<1||length>4)throw error("rangecheck: DCT components");
            return length;
        }
        return 0;
    }

    DctDecoder decoder(Dictionary params){
        // A self-contained JPEG supplies the frame. Validate any dictionary
        // hints and retain only bounded copies of the out-of-band tables.
        if(params.containsKey("Columns"))state.parameterInt(params.get("Columns"),1,65535);
        if(params.containsKey("Rows"))state.parameterInt(params.get("Rows"),1,65535);
        int colors=components(params);
        if(params.containsKey("HSamples")||params.containsKey("VSamples")){
            int[] h=dctSampling(params,"HSamples",colors),v=dctSampling(params,"VSamples",colors);
            int blocks=0;
            for(int i=0;i<colors;i++)blocks+=h[i]*v[i];
            if(blocks>10)throw error("rangecheck: DCT sampling");
        }
        var quant=params.containsKey("QuantTables")||params.containsKey("QFactor")
                ?dctQuantization(params,colors):new int[0][];
        var codes=dctHuffman(params,colors);
        if(codes.length==0&&quant.length==0||outer.dctDecoder==null)return outer.dctDecoder;
        DctEncoder.validateCodes(codes,colors);
        return new DctTables(outer.dctDecoder,quant,codes,outer.maxSourceChars);
    }
}
