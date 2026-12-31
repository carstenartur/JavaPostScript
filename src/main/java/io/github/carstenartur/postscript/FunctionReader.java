package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import io.github.carstenartur.postscript.ContinuousShading.Function;
import io.github.carstenartur.postscript.Interpreter.Dictionary;
import io.github.carstenartur.postscript.Interpreter.State;

import static io.github.carstenartur.postscript.Interpreter.*;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.PatternOperators.required;

/** Parse PLRM §3.10 dictionaries into immutable functions before retaining a drawing. */
final class FunctionReader {
    private final State state;
    private final Interpreter outer;

    FunctionReader(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    Function read(Object value,int components,int inputs){
        if(!(value instanceof List<?> list))return dictionary(value,components,inputs,0);
        state.readable(list);
        if(list.size()!=components)throw error("rangecheck: function channels");
        var channels=new ArrayList<Function>();
        for(Object entry:list){
            var channel=dictionary(entry,1,inputs,1);
            if(!channels.isEmpty()&&!channel.domain().equals(channels.getFirst().domain()))
                throw error("rangecheck: function channel domains");
            channels.add(channel);
        }
        return new ContinuousShading.Channels(channels.getFirst().domain(),channels);
    }

    private double[] intervals(Dictionary d,String key,int count){
        Object value=required(d,key);
        if(!(value instanceof List<?> list))throw error("typecheck");
        state.readable(list);
        if(list.size()!=2*count)throw error("rangecheck: "+key);
        double[] values=state.numberArray(value,2*count);
        for(int i=0;i<values.length;i+=2)
            if(values[i]>values[i+1])throw error("rangecheck: "+key);
        return values;
    }

    private Function dictionary(Object value,int components,int inputs,int depth){
        state.tick();
        if(depth>8)throw error("limitcheck: shading function nesting");
        if(!(value instanceof Dictionary d))throw error("typecheck");
        state.readable(d);
        int type=integer(required(d,"FunctionType"));
        double[] domain=intervals(d,"Domain",inputs);
        double[] range=d.containsKey("Range")?intervals(d,"Range",components):new double[0];
        return switch(type){
            case 0 -> sampled(d,domain,range,depth);
            case 2 -> exponential(d,domain,range,components);
            case 3 -> stitching(d,domain,range,components,depth);
            // The calculator dictionary is an extension to Table 3.12.
            case 4 -> {
                if(range.length==0)throw error("rangecheck: calculator range");
                var body=state.calculatorBlock(procedure(required(d,"Function")),0,new int[]{0});
                yield new CalculatorFunction(state.boxed(domain),state.boxed(range),body);
            }
            default -> throw error("rangecheck: shading function type");
        };
    }

    private Function sampled(Dictionary d,double[] domain,double[] range,int depth){
        if(range.length==0)throw error("rangecheck: sampled function range");
        int inputs=domain.length/2;
        if(!(required(d,"Size") instanceof List<?> sizes))throw error("typecheck");
        state.readable(sizes);
        if(sizes.size()!=inputs)throw error("rangecheck: function dimensions");
        int n=integer(sizes.getFirst()),m=inputs==2?integer(sizes.get(1)):1;
        int bits=integer(required(d,"BitsPerSample"));
        int order=integer(d.getOrDefault("Order",1.0));
        if(n<1||n>65536||m<1||m>65536||!ContinuousShading.samplePrecision(bits)||order!=1&&order!=3)
            throw error("rangecheck: sampled function");
        double[] encode=d.containsKey("Encode")?state.numberArray(d.get("Encode"),domain.length)
                :inputs==1?new double[]{0,n-1}:new double[]{0,n-1,0,m-1};
        double[] decode=d.containsKey("Decode")?state.numberArray(d.get("Decode"),range.length):range;
        long length=((long)n*m*(range.length/2)*bits+7)/8;
        if(length>outer.maxImageSamples||length>outer.limit)throw error("limitcheck: function samples");
        Object source=required(d,"DataSource");
        if(state.streams.isFile(source)){
            // A sampled function always starts at byte zero, also on reuse.
            Object file=FileView.forReading(source);
            if(file instanceof VirtualFile seekable)seekable.seek(0);
            else if(outer.languageLevel!=LanguageLevel.COMPATIBILITY)throw error("ioerror: sampled function source");
        }else if(!(source instanceof String||source instanceof PsString))throw error("typecheck: function data source");
        byte[] data=new byte[(int)length];
        state.images.readSamples(source,depth,data);
        var xs=state.boxed(domain);
        var ys=state.boxed(range);
        var encoded=state.boxed(encode);
        var decoded=state.boxed(decode);
        return inputs==1?new ContinuousShading.Sampled(xs,ys,n,bits,encoded,decoded,data,order)
                :new ContinuousShading.SampledGrid(xs,ys,n,m,bits,encoded,decoded,data,order);
    }

    private Function exponential(Dictionary d,double[] domain,double[] range,int components){
        double[] c0=d.containsKey("C0")?state.numberArray(d.get("C0"),components):new double[]{0};
        double[] c1=d.containsKey("C1")?state.numberArray(d.get("C1"),components):new double[]{1};
        double n=number(required(d,"N"));
        if(domain.length!=2||c0.length!=components||c1.length!=components||
                domain[0]<0&&!PsNumbers.integral(n)||n<0&&domain[0]<=0&&domain[1]>=0||
                !Double.isFinite(Math.pow(domain[0],n))||!Double.isFinite(Math.pow(domain[1],n)))
            throw error("rangecheck: exponential function");
        return new ContinuousShading.Exponential(state.boxed(domain),state.boxed(range),state.boxed(c0),state.boxed(c1),n);
    }

    private Function stitching(Dictionary d,double[] domain,double[] range,int components,int depth){
        if(domain.length!=2)throw error("rangecheck: stitching dimensions");
        if(!(required(d,"Functions") instanceof List<?> functions))throw error("typecheck");
        state.readable(functions);
        if(functions.isEmpty()||functions.size()>64)throw error("rangecheck: stitching functions");
        double[] bounds=state.numberArray(required(d,"Bounds"),functions.size()-1);
        double[] encode=state.numberArray(required(d,"Encode"),2*functions.size());
        double previous=domain[0];
        for(double b:bounds){
            if(b<=previous||b>=domain[1])throw error("rangecheck: stitching bounds");
            previous=b;
        }
        var parsed=new ArrayList<Function>();
        for(Object child:functions)parsed.add(dictionary(child,components,1,depth+1));
        return new ContinuousShading.Stitching(state.boxed(domain),state.boxed(range),parsed,state.boxed(bounds),state.boxed(encode));
    }
}
