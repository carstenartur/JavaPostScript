package io.github.carstenartur.postscript;

import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Color spaces, tint transforms and device color parameters (PLRM §§4.8 and 7). */
final class ColorOperators {
    private final State state;
    private final Interpreter outer;

    ColorOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    void popDeviceColor(GraphicsState.Space space){
        switch(space){
            case DeviceGray -> state.graphics.gray(state.stack.popNumber());
            case DeviceRGB -> {double b=state.stack.popNumber(),g=state.stack.popNumber(),r=state.stack.popNumber();state.graphics.rgb(r,g,b);}
            case DeviceCMYK -> {double k=state.stack.popNumber(),y=state.stack.popNumber(),m=state.stack.popNumber(),c=state.stack.popNumber();state.graphics.cmyk(c,m,y,k);}
        }
    }
    private boolean explicit(){return outer.languageLevel!=LanguageLevel.COMPATIBILITY;}

    void checkColorChange(){
        state.textOperators.checkGlyphPaint();
        if(state.patterns.uncoloredPattern)throw error(explicit()?"undefined":"invalidaccess");
    }

    // Sample PostScript callbacks through the job's execution stack so that
    // names, access attributes and execution budgets match ordinary code.
    private double component(Procedure proc,double value){
        int before=state.stack.size();
        state.stack.pushReal(value);
        state.runProcedure(proc,state.executionFrames.size()+1);
        if(state.stack.size()!=before+1)throw error("rangecheck: color procedure result");
        return state.stack.popNumber();
    }

    private ToneMapping tone(Procedure proc,boolean signed){
        double low=signed?-1:0;
        var samples=new double[257];
        if(explicit()){
            for(int i=0;i<samples.length;i++){
                state.tick();
                samples[i]=Math.clamp(component(proc,i/256.0),low,1);
            }
        }else{
            var block=state.calculatorBlock(proc,0,new int[]{0},false,new HashMap<>());
            var function=new CalculatorFunction(List.of(0d,1d),List.of(low,1d),block);
            for(int i=0;i<samples.length;i++){
                for(int j=0;j<function.estimate();j++)state.tick();
                samples[i]=function.component(i/256.0,0);
            }
        }
        return new ToneMapping(proc,samples);
    }
    GraphicsState.ColorSetup.Screen screen(Object freq,Object angle,Object spot){
        double f=number(freq),a=number(angle);if(f<=0||!Double.isFinite(a))throw error("rangecheck: screen");
        var p=procedure(spot);state.readable(p);return new GraphicsState.ColorSetup.Screen(f,a,p);
    }
    private void sampleSpot(GraphicsState.ColorSetup.Screen screen,int depth){
        // Resolve cell boundary ties inside the half-open spot domain. Continuous
        // tone output retains the original spot procedure for currentscreen.
        int side=Math.clamp(Math.round(72*(outer.rasterDevice==null?1:outer.rasterDevice.pixelsPerPoint())/screen.frequency()),1,64);
        for(int y=0;y<side;y++)for(int x=0;x<side;x++){
            state.tick();int before=state.stack.size();
            state.push(2d*x/side-1+0.0005);state.push(1-2d*y/side-0.001);
            state.runProcedure(screen.spot(),depth+1);
            if(state.stack.size()!=before+1)throw error("rangecheck: spot function");
            state.stack.popNumber();
        }
    }
    List<GraphicsState.ColorSetup.Screen> screens(){
        var values=state.graphics.colors().screens;if(!values.isEmpty())return values;
        var spot=new Procedure(List.of(Command.of("pop"),Command.of("pop"),0d));
        var screen=new GraphicsState.ColorSetup.Screen(60,0,spot);return List.of(screen,screen,screen,screen);
    }
    Dictionary halftone(){
        Object value=state.graphics.colors().halftone;if(value instanceof Dictionary d)return d;
        var s=screens().getLast();var d=new Dictionary();d.put("HalftoneType",1d);d.put("Frequency",s.frequency());d.put("Angle",s.angle());d.put("SpotFunction",s.spot());return d;
    }
    void setHalftone(Dictionary d){
        state.readable(d);int type=integer(d.get("HalftoneType"));
        if(type==1){var s=screen(d.get("Frequency"),d.get("Angle"),d.get("SpotFunction"));state.graphics.colors().screens=List.of(s,s,s,s);}
        else if(type==3){
            int width=state.parameterInt(d.get("Width"),1,65535),height=state.parameterInt(d.get("Height"),1,65535);
            String thresholds=state.textOperand(d.get("Thresholds"));
            if((long)width*height!=thresholds.length()||thresholds.length()>outer.limit)throw error("rangecheck: threshold dimensions");
            state.graphics.colors().threshold=new GraphicsModel.Threshold(width,height,thresholds);
            state.graphics.colors().screens=List.of();
        }
        else if(type==5){
            List<GraphicsState.ColorSetup.Screen> list=new ArrayList<>();Object fallback=d.get("Default");
            for(String name:List.of("Red","Green","Blue","Gray")){
                Object value=d.getOrDefault(name,fallback);if(!(value instanceof Dictionary channel))throw error("typecheck");
                state.readable(channel);if(integer(channel.get("HalftoneType"))!=1)throw error("rangecheck: halftone component");
                list.add(screen(channel.get("Frequency"),channel.get("Angle"),channel.get("SpotFunction")));
            }state.graphics.colors().screens=List.copyOf(list);
        }else throw error("rangecheck: unsupported halftone type");
        if(type!=3)state.graphics.colors().threshold=null;state.graphics.colors().halftone=d;
    }
    record Tint(List<String> inks,CalculatorFunction function,Procedure callback){}
    record ColorDefinition(List<?> source,String type,String alternate,int inputs,int high,double[] lookup,
                           Tint tint,Dictionary cie,ColorDefinition base){
        boolean usesCie(){return cie!=null||base!=null&&base.usesCie();}
        boolean deviceEquivalent(){
            if(base!=null)return base.deviceEquivalent();
            return cie==null&&(tint==null||!tint.inks().contains("All")&&!tint.inks().contains("None"));
        }
    }
    int colorComponents(String name){return switch(name){case "DeviceGray"->1;case "DeviceRGB"->3;case "DeviceCMYK"->4;default->throw error("rangecheck: alternate color space");};}
    String colorName(Object value){if(!(value instanceof Name n))throw error("typecheck: color space");return n.text();}
    String deviceName(Object value){
        if(value instanceof List<?> array&&array.size()==1){state.readable(array);value=array.getFirst();}
        return colorName(value);
    }
    // PLRM §4.8.4. A nested space is either an Indexed base or a tint's
    // alternative. Validate the family before descending so even a cyclic
    // PostScript array cannot recurse beyond Indexed -> tint -> CIE.
    private ColorDefinition nestedColor(Object value,boolean indexed){
        if(!(value instanceof List<?> array))return null;
        state.readable(array);
        if(array.size()<=1)return null;
        String name=colorName(array.getFirst());
        if(indexed&&(name.equals("Separation")||name.equals("DeviceN"))){
            if(outer.languageLevel==LanguageLevel.LEVEL_2)throw error("undefined: Indexed base");
        }else if(!CIE_SPACES.contains(name))throw error("rangecheck: nested color space");
        return customColor(array);
    }
    private static final Set<String> CIE_SPACES=Set.of("CIEBasedA","CIEBasedABC","CIEBasedDEF","CIEBasedDEFG");

    private double[] indexedPalette(Object lookup,int high,int components,boolean cie){
        int length=(high+1)*components;
        if(lookup instanceof Procedure proc){
            if(!explicit())state.readable(proc);
            int depth=state.executionFrames.size()+1;
            var palette=new double[length];
            for(int index=0;index<=high;index++){
                state.tick();int before=state.stack.size();
                state.push((double)index);state.runProcedure(proc,depth);
                if(state.stack.size()!=before+components)throw error("rangecheck: palette components");
                for(int i=components-1;i>=0;i--){
                    double value=state.stack.popNumber();
                    // CIE coordinates can be signed or larger than one.
                    palette[index*components+i]=cie?value:Math.clamp(value,0,1);
                }
            }
            return palette;
        }
        String bytes=state.textOperand(lookup);
        if(bytes.length()<length||outer.languageLevel!=LanguageLevel.COMPATIBILITY&&bytes.length()!=length)
            throw error("rangecheck: color lookup");
        var palette=new double[length];
        for(int i=0;i<length;i++){state.tick();palette[i]=(bytes.charAt(i)&255)/255d;}
        return palette;
    }

    // Keep an exportable calculator when possible. A user-defined name
    // or an execute-only procedure requires normal PostScript evaluation.
    private CalculatorFunction.Block compileTint(Procedure transform){
        if(explicit()){
            if(state.executeOnlyObjects.contains(transform))return null;
            for(Object token:transform.body()){
                state.tick();
                if(token instanceof Command cmd&&state.lookup(cmd.text())!=cmd.opcode())return null;
            }
        }
        try{return state.calculatorBlock(transform,0,new int[]{0},false,new HashMap<>());}
        catch(IllegalArgumentException ex){
            if(explicit()&&ex.getMessage()!=null&&ex.getMessage().startsWith("unsupported:"))return null;
            throw ex;
        }
    }

    private ColorDefinition tintSpace(List<?> a,String type){
        boolean separation=type.equals("Separation");
        if(a.size()!=4&&(separation||a.size()!=5))throw error("rangecheck");
        List<?> names;
        if(separation)names=List.of(a.get(1));
        else if(a.get(1) instanceof List<?> list){state.readable(list);names=list;}
        else throw error("typecheck: colorant names");
        if(names.isEmpty()||names.size()>32)throw error("rangecheck: colorant count");
        var inks=new ArrayList<String>();
        for(Object entry:names){
            var name=state.dictionaryKey(entry);
            if(inks.contains(name))throw error("rangecheck: duplicate colorant");
            if(!separation&&outer.languageLevel!=LanguageLevel.COMPATIBILITY&&(name.equals("All")||name.equals("None")))
                throw error("rangecheck: DeviceN colorant");
            inks.add(name);
        }
        CalculatorFunction.Block block;
        Procedure callback=null;
        String alternate;
        ColorDefinition base=null;
        if(separation&&(inks.contains("All")||inks.contains("None"))){
            // Registration marks use the complement of the tint on a
            // composite display. Neither special name uses the caller's
            // alternate or executes the supplied tint procedure.
            alternate="DeviceGray";
            block=new CalculatorFunction.Block(List.of(new CalculatorFunction.Literal(1),
                    CalculatorFunction.Operator.EXCH,CalculatorFunction.Operator.SUB));
        }else{
            base=nestedColor(a.get(2),false);
            alternate=base==null?deviceName(a.get(2)):base.alternate();
            Procedure transform=state.controlProcedure(a.get(3));
            block=compileTint(transform);
            if(block==null)callback=transform;
        }
        int outputs=base==null?colorComponents(alternate):base.inputs();
        var domain=new ArrayList<Double>();
        var range=new ArrayList<Double>();
        for(int j=0;j<names.size();j++){domain.add(0d);domain.add(1d);}
        for(int j=0;j<outputs;j++){
            // The selected CIE space applies its own RangeA/ABC/DEF/DEFG.
            range.add(base==null?0d:-Double.MAX_VALUE);
            range.add(base==null?1d:Double.MAX_VALUE);
        }
        var tint=new Tint(List.copyOf(inks),block==null?null:new CalculatorFunction(domain,range,block),callback);
        return new ColorDefinition(List.copyOf(a),type,alternate,names.size(),0,null,tint,null,base);
    }
    ColorDefinition customColor(List<?> a){
        String type=colorName(a.getFirst());
        if(!outer.languageLevel.resource("ColorSpaceFamily",type))throw error("rangecheck");
        if(type.equals("Indexed")){
            if(a.size()!=4)throw error("rangecheck");
            var base=nestedColor(a.get(1),true);
            String alt=base==null?deviceName(a.get(1)):base.alternate();
            int n=base==null?colorComponents(alt):base.inputs();
            int high=state.parameterInt(a.get(2),0,4095);
            var lookup=indexedPalette(a.get(3),high,n,base!=null&&base.cie()!=null);
            return new ColorDefinition(List.copyOf(a),type,alt,1,high,lookup,null,null,base);
        }
        if(type.equals("Separation")||type.equals("DeviceN"))return tintSpace(a,type);
        if(CIE_SPACES.contains(type)){
            if(a.size()!=2||!(a.get(1) instanceof Dictionary d))throw error("typecheck: CIE color");
            state.readable(d);
            if(d.containsKey("BlackPoint"))blackPoint(d);
            int count=type.equals("CIEBasedA")?1:type.equals("CIEBasedDEFG")?4:3;
            return new ColorDefinition(List.copyOf(a),type,"DeviceRGB",count,0,null,null,d,null);
        }
        throw error("rangecheck: unsupported color space");
    }
    void alternateColor(String space,double[] components){
        switch(space){case "DeviceGray"->state.graphics.gray(components[0]);case "DeviceRGB"->state.graphics.rgb(components[0],components[1],components[2]);case "DeviceCMYK"->state.graphics.cmyk(components[0],components[1],components[2],components[3]);default->throw error("rangecheck");}
    }
    IdentityHashMap<Procedure,SampleCache> imageFunctions;
    final class SampleCache {
        final CalculatorFunction function;
        final double[] samples=new double[256];
        final boolean[] known=new boolean[256];
        SampleCache(Procedure procedure,double low,double high){
            function=new CalculatorFunction(List.of(low,high),List.of(-1e9,1e9),
                    state.calculatorBlock(procedure,0,new int[]{0},false,new HashMap<>()));
        }
        double decode(double x){
            int index=(int)Math.round(x*255);
            boolean exact=index>=0&&index<256&&Double.compare(x,index/255d)==0;
            if(exact&&known[index])return samples[index];
            for(int n=function.estimate();n>0;n--)state.tick();
            double result=function.component(x,0);
            if(exact){samples[index]=result;known[index]=true;}
            return result;
        }
    }
    double[] decodeCie(double[] value,Dictionary d,String rangeKey,String decodeKey){
        var range=d.containsKey(rangeKey)?state.numberArray(d.get(rangeKey),value.length*2):java.util.stream.IntStream.range(0,value.length*2).mapToDouble(j->j%2).toArray();
        Object raw=d.get(decodeKey);List<?> procedures=raw==null?List.of():raw instanceof Procedure p?List.of(p):raw instanceof List<?> list?list:List.of();
        if(raw instanceof List<?>)state.readable(raw);
        if(raw!=null&&procedures.size()!=value.length)throw error("rangecheck: CIE decode");
        var out=new double[value.length];
        for(int j=0;j<out.length;j++){state.tick();double low=range[2*j],high=range[2*j+1];if(low>high)throw error("rangecheck");double x=Math.clamp(value[j],low,high);
            value[j]=x; // currentcolor reports the clipped input, before decoding.
            if(raw!=null){
                var proc=state.controlProcedure(procedures.get(j));
                if(explicit()){
                    out[j]=component(proc,x);
                    continue;
                }
                var cache=imageFunctions==null?null:imageFunctions.get(proc);
                if(cache==null||Double.compare(cache.function.domain().get(0),low)!=0||Double.compare(cache.function.domain().get(1),high)!=0){
                    cache=new SampleCache(proc,low,high);
                    if(imageFunctions!=null&&imageFunctions.size()<16)imageFunctions.put(proc,cache);
                }
                x=cache.decode(x);
            }
            out[j]=x;
        }
        return out;
    }
    // PLRM Tables 4.6 and 4.7. The last two dimensions are packed into each string.
    double[] cieTable(Dictionary d,double[] values){
        int n=values.length;String suffix=n==3?"DEF":"DEFG",axes=n==3?"HIJ":"HIJK";
        double[] v=decodeCie(values,d,"Range"+suffix,"Decode"+suffix);
        if(!(d.get("Table") instanceof List<?> table)||table.size()!=n+1)throw error("rangecheck: CIE table");
        double[] bounds=d.containsKey("Range"+axes)?state.numberArray(d.get("Range"+axes),2*n):null;
        double[] abc=lookupTable(v,table,bounds,3);
        if(d.containsKey("RangeABC")){
            double[] range=state.numberArray(d.get("RangeABC"),6);
            for(int j=0;j<3;j++)abc[j]=range[2*j]+abc[j]*(range[2*j+1]-range[2*j]);
        }
        return abc;
    }
    double[] lookupTable(double[] values,List<?> table,double[] bounds,int channels){
        state.readable(table);
        int[] sizes=new int[values.length];
        for(int j=0;j<sizes.length;j++)sizes[j]=state.parameterInt(table.get(j),1,65535);
        return CieColor.interpolate(values,sizes,bounds,table.get(sizes.length),channels,state::readable,state::tick);
    }
    double[] encodeCie(double[] values,Object encoders,double[] bounds){
        List<?> procedures=encoders==null?List.of():encoders instanceof List<?> list?list:null;
        if(procedures==null||encoders!=null&&procedures.size()!=values.length)throw error("rangecheck: CRD encoding");
        state.readable(procedures);
        for(int j=0;j<values.length;j++){
            state.tick();
            double lo=bounds[2*j],hi=bounds[2*j+1];
            if(lo>hi)throw error("rangecheck: CRD bounds");
            if(encoders!=null&&explicit()){
                values[j]=Math.clamp(component(state.controlProcedure(procedures.get(j)),values[j]),lo,hi);
            }else if(encoders!=null){
                var block=state.calculatorBlock(procedure(procedures.get(j)),0,new int[]{0});
                values[j]=new CalculatorFunction(List.of(-Double.MAX_VALUE,Double.MAX_VALUE),List.of(lo,hi),block).component(values[j],0);
            }else values[j]=Math.clamp(values[j],lo,hi);
        }
        return values;
    }
    private double[] blackPoint(Dictionary d){
        if(!d.containsKey("BlackPoint"))return new double[3];
        double[] black=state.numberArray(d.get("BlackPoint"),3);
        for(double value:black)if(value<0)throw error("rangecheck: CIE black point");
        return black;
    }
    private double[] whitePoint(Dictionary d){
        double[] white=state.numberArray(d.get("WhitePoint"),3);
        if(white[0]<=0||white[1]!=1||white[2]<=0)throw error("rangecheck: CIE white point");
        return white;
    }
    private void installColorRendering(Object operand){
        checkColorChange();
        if(!(operand instanceof Dictionary d))throw error("typecheck");
        state.readable(d);
        if(explicit()&&!d.containsKey("ColorRenderingType"))throw error("undefined");
        if(integer(d.get("ColorRenderingType"))!=1)throw error("rangecheck");
        if(d.containsKey("WhitePoint"))whitePoint(d);
        if(d.containsKey("BlackPoint"))blackPoint(d);
        if(explicit()&&(!d.containsKey("WhitePoint")||!d.containsKey("TransformPQR")))throw error("undefined");
        if(d.containsKey("TransformPQR")){
            if(!(d.get("TransformPQR") instanceof List<?> list)||list.size()!=3)
                throw error("rangecheck: TransformPQR");
            state.readable(list);
            for(Object value:list)state.controlProcedure(value);
        }
        var setup=state.graphics.colors();
        Object old=setup.rendering;
        setup.rendering=d==state.resourceManager.defaultRendering()?null:d;
        // Rendering is cached with the current color. Recompute it when
        // the CRD changes, preserving the original index or tint.
        if(setup.customSpace instanceof ColorDefinition space&&space.usesCie()){
            boolean installed=false;
            try{
                setCustomColor(space,state.numberArray(setup.customComponents,space.inputs()));
                installed=true;
            }finally{
                if(!installed)setup.rendering=old;
            }
        }
    }
    private ColorAdaptation.Transform adaptation(Procedure proc){
        if(!explicit()){
            var block=state.calculatorBlock(proc,0,new int[]{0},true);
            return (points,value)->CalculatorFunction.adapt(block,points,value);
        }
        return (points,value)->{
            int before=state.stack.size();
            for(double[] point:points){
                var coordinates=state.allocated(new PsArray(state.boxed(point).toArray()));
                state.makeReadonly(coordinates);
                state.push(coordinates);
            }
            state.stack.pushReal(value);
            state.runProcedure(proc,state.executionFrames.size()+1);
            if(state.stack.size()!=before+1)throw error("rangecheck: TransformPQR result");
            return state.stack.popNumber();
        };
    }

    double[] renderCie(double[] xyz,double[] white,Dictionary source,Dictionary d){
        state.readable(d);
        double[] identity={1,0,0,0,1,0,0,0,1},unit={0,1,0,1,0,1};
        double[] target=whitePoint(d),black=blackPoint(source),targetBlack=blackPoint(d);
        // PLRM §7.1.2 step 2 is the identity when both points agree.
        if(!Arrays.equals(white,target)||!Arrays.equals(black,targetBlack)){
            ColorAdaptation.Transform[] transforms=null;
            if(d.containsKey("TransformPQR")){
                if(!(d.get("TransformPQR") instanceof List<?> list)||list.size()!=3)
                    throw error("rangecheck: TransformPQR");
                state.readable(list);
                transforms=new ColorAdaptation.Transform[3];
                for(int j=0;j<3;j++)transforms[j]=adaptation(state.controlProcedure(list.get(j)));
            }
            xyz=ColorAdaptation.apply(xyz,white,black,target,targetBlack,
                    d.containsKey("MatrixPQR")?state.numberArray(d.get("MatrixPQR"),9):identity,
                    d.containsKey("RangePQR")?state.numberArray(d.get("RangePQR"),6):unit,transforms);
        }
        double[] lmn=CieColor.matrix3(xyz,d.containsKey("MatrixLMN")?state.numberArray(d.get("MatrixLMN"),9):identity);
        encodeCie(lmn,d.get("EncodeLMN"),d.containsKey("RangeLMN")?state.numberArray(d.get("RangeLMN"),6):unit);
        double[] abc=CieColor.matrix3(lmn,d.containsKey("MatrixABC")?state.numberArray(d.get("MatrixABC"),9):identity);
        double[] bounds=d.containsKey("RangeABC")?state.numberArray(d.get("RangeABC"),6):unit;
        encodeCie(abc,d.get("EncodeABC"),bounds);
        if(!d.containsKey("RenderTable"))return abc;
        if(!(d.get("RenderTable") instanceof List<?> table)||table.size()<5)throw error("rangecheck: RenderTable");
        state.readable(table);
        int channels=state.parameterInt(table.get(4),3,4);
        if(table.size()!=channels+5)throw error("rangecheck: RenderTable encoders");
        var out=encodeCie(lookupTable(abc,table,bounds,channels),table.subList(5,table.size()),
                channels==3?unit:new double[]{0,1,0,1,0,1,0,1});
        if(channels==3)return out;
        var rgb=outer.cmykTransform==null?GraphicsModel.Color.fromCmyk(out[0],out[1],out[2],out[3]):
                CmykColorTransform.convert(outer.cmykTransform,out[0],out[1],out[2],out[3]);
        return new double[]{rgb.red(),rgb.green(),rgb.blue()};
    }
    double[] cieRgb(ColorDefinition definition,double[] v){
        var d=definition.cie();
        if(definition.type().startsWith("CIEBasedDEF"))v=cieTable(d,v);
        double[] white=whitePoint(d);
        double[] lm;
        if(v.length==1){double[] a=decodeCie(v,d,"RangeA","DecodeA");double[] m=d.containsKey("MatrixA")?state.numberArray(d.get("MatrixA"),3):new double[]{1,1,1};lm=new double[]{m[0]*a[0],m[1]*a[0],m[2]*a[0]};}
        else lm=CieColor.matrix3(decodeCie(v,d,"RangeABC","DecodeABC"),d.containsKey("MatrixABC")?state.numberArray(d.get("MatrixABC"),9):new double[]{1,0,0,0,1,0,0,0,1});
        double[] xyz=CieColor.matrix3(decodeCie(lm,d,"RangeLMN","DecodeLMN"),d.containsKey("MatrixLMN")?state.numberArray(d.get("MatrixLMN"),9):new double[]{1,0,0,0,1,0,0,0,1});
        if(state.graphics.colors().rendering instanceof Dictionary crd&&crd.containsKey("WhitePoint"))
            return renderCie(xyz,white,d,crd);
        return CieColor.toSrgb(xyz,white);
    }
    private double[] indexedValues(ColorDefinition d,double[] inputs){
        int index=(int)Math.clamp(Math.floor(inputs[0]+.5),0,d.high());
        inputs[0]=index;
        int n=d.base()==null?colorComponents(d.alternate()):d.base().inputs();
        return Arrays.copyOfRange(d.lookup(),index*n,(index+1)*n);
    }
    double[] customAlternate(ColorDefinition d,double[] inputs){
        if(inputs.length!=d.inputs())throw error("rangecheck: color components");
        if(d.cie()!=null)return cieRgb(d,inputs);
        double[] values=d.lookup()!=null?indexedValues(d,inputs):tintValues(d,inputs);
        return d.base()==null?values:customAlternate(d.base(),values);
    }
    private double[] tintValues(ColorDefinition d,double[] inputs){
        for(int j=0;j<inputs.length;j++)inputs[j]=Math.clamp(inputs[j],0,1);
        if(outer.rasterDevice!=null&&d.type().equals("Separation")){
            // A raster preview interpolates a 512-entry tint table. Evaluate
            // only the two neighbours. Preserve the actual tint for plates.
            double at=inputs[0]*511;
            int low=(int)at;
            double[] out=evaluateTint(d,new double[]{low/511.0});
            if(at>low){
                double[] high=evaluateTint(d,new double[]{(low+1)/511.0});
                for(int i=0;i<out.length;i++)out[i]+=(at-low)*(high[i]-out[i]);
            }
            return out;
        }
        return evaluateTint(d,inputs);
    }
    double[] evaluateTint(ColorDefinition d,double[] inputs){
        var function=d.tint().function();
        if(function==null){
            int count=d.base()==null?colorComponents(d.alternate()):d.base().inputs();
            int before=state.stack.size();
            for(double value:inputs)state.stack.pushReal(value);
            state.runProcedure(d.tint().callback(),state.executionFrames.size()+1);
            if(state.stack.size()!=before+count)throw error("rangecheck: tint components");
            double[] values=new double[count];
            for(int j=count-1;j>=0;j--){
                double v=state.stack.popNumber();
                values[j]=d.base()==null?Math.clamp(v,0,1):v;
            }
            return values;
        }
        for(int n=function.estimate();n>0;n--)state.tick();
        return function.evaluate(inputs);
    }
    void setCustomColor(ColorDefinition d,double[] inputs){
        if(d.lookup()!=null&&d.base()!=null){
            // Preserve base ink metadata on vector marks while currentcolor
            // continues to expose the selected index.
            setCustomColor(d.base(),indexedValues(d,inputs));
        }else{
            double[] alt=customAlternate(d,inputs);
            alternateColor(d.alternate(),alt);
            // Only a device alternate can be paired directly with the
            // original tint procedure in a native PDF color space.
            if(d.tint()!=null&&d.base()==null&&d.tint().function()!=null){
                var names=d.tint().inks();
                state.graphics.colors().spot=new GraphicsModel.Spot(names,state.boxed(inputs),d.alternate(),
                        d.tint().function(),d.type().equals("Separation"));
                state.graphics.colors().noInk=names.stream().allMatch("None"::equals);
            }
        }
        state.graphics.colors().customSpace=d;
        state.graphics.colors().customComponents=state.boxed(inputs);
    }
    // PLRM §7.1.3. These procedures belong to a ProcSet, outside systemdict.
    private Dictionary colorRenderingSet;
    private Procedure deviceNameProcedure(Opcode query,String key){
        var name=new Name(key);
        return state.builtInProcedure(query,Opcode.DUP,name,Opcode.KNOWN,
                state.builtInProcedure(name,Opcode.GET),state.builtInProcedure(Opcode.POP,new Name("none")),Opcode.IFELSE);
    }
    Dictionary colorRenderingProcedures(){
        if(colorRenderingSet==null){
            var d=new Dictionary();
            d.put("GetPageDeviceName",deviceNameProcedure(Opcode.CURRENTPAGEDEVICE,"PageDeviceName"));
            d.put("GetHalftoneName",deviceNameProcedure(Opcode.CURRENTHALFTONE,"HalftoneName"));
            d.put("GetSubstituteCRD",state.builtInProcedure(Opcode.DUP,Opcode.TYPE,new Name("nametype"),Opcode.EQ,
                    state.builtInProcedure(Opcode.POP),state.builtInProcedure(Opcode.CVN,Opcode.POP),Opcode.IFELSE,
                    new Name("DefaultColorRendering")));
            d.readOnly=true;
            state.globalObjects.add(d);
            colorRenderingSet=d;
        }
        return colorRenderingSet;
    }
    private Name renderingName(Dictionary set,String key,int depth){
        if(!set.containsKey(key))throw error("undefined");
        state.executeValue(procedure(set.get(key)),depth);
        if(!(state.pop() instanceof Name name))throw error("typecheck");
        return name;
    }
    private void findColorRendering(int depth){
        Object intent=state.pop();
        String prefix=state.resourceManager.resourceName(intent);
        var category=state.resourceManager.resourceCategory("ProcSet","ColorRendering");
        Object value=category==null?colorRenderingProcedures():category.get("ColorRendering");
        if(!(value instanceof Dictionary set))throw error("typecheck");
        state.readable(set);
        Name device=renderingName(set,"GetPageDeviceName",depth);
        Name screen=renderingName(set,"GetHalftoneName",depth);
        String key=prefix+"."+device.text()+"."+screen.text();
        if(state.resourceManager.resourceCategory("ColorRendering",key)!=null){
            state.push(new Name(key));state.push(true);
        }else{
            state.push(intent);
            state.push(renderingName(set,"GetSubstituteCRD",depth));state.push(false);
        }
    }
    // PLRM §§7.2 and 8.2. Device queries operate on logical components.
    // Keep the historical preview-based queries in compatibility mode.
    private boolean canQueryDeviceColor(){
        if(outer.languageLevel==LanguageLevel.COMPATIBILITY)return true;
        if(state.graphics.patternSpace())return false;
        return !(state.graphics.colors().customSpace instanceof ColorDefinition d)||d.deviceEquivalent();
    }
    private double currentGray(){
        if(!canQueryDeviceColor())return 0;
        if(state.graphics.space()!=GraphicsState.Space.DeviceCMYK||outer.languageLevel==LanguageLevel.COMPATIBILITY)
            return state.graphics.gray();
        double[] v=state.graphics.cmyk();
        return 1-Math.min(1,.30*v[0]+.59*v[1]+.11*v[2]+v[3]);
    }
    private GraphicsModel.Color currentRgb(){
        if(!canQueryDeviceColor())return new GraphicsModel.Color(0,0,0);
        if(state.graphics.space()!=GraphicsState.Space.DeviceCMYK||outer.languageLevel==LanguageLevel.COMPATIBILITY)
            return state.graphics.color();
        double[] v=state.graphics.cmyk();
        return GraphicsModel.Color.fromCmyk(v[0],v[1],v[2],v[3]);
    }

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case SETTRANSFER, SETCOLORTRANSFER, SETBLACKGENERATION, SETUNDERCOLORREMOVAL,
                    SETCOLORSCREEN, SETSCREEN, SETHALFTONE -> checkColorChange();
            default -> { }
        }
        switch(opcode){
            case CURRENTGRAY -> state.stack.pushReal(currentGray());
            case CURRENTCMYKCOLOR -> {for(double component:canQueryDeviceColor()?state.graphics.cmyk():new double[4])state.stack.pushReal(component);}
            case CURRENTCOLORSPACE -> {
                if(state.graphics.colors().customSpace instanceof ColorDefinition d){state.push(state.allocated(new PsArray(d.source().toArray())));break;}
                var values=new ArrayList<Object>();values.add(new Name(state.graphics.patternSpace()?"Pattern":state.graphics.space().name()));
                if(state.graphics.patternSpace()&&state.graphics.patternBase()!=null)values.add(new Name(state.graphics.patternBase().name()));
                state.push(state.allocated(values));
            }
            case SETTRANSFER -> {var t=tone(procedure(state.pop()),false);state.graphics.colors().transfer=new ToneMapping.Transfer(t,t,t,t);}
            case CURRENTTRANSFER -> state.push(state.graphics.colors().transfer.gray.procedure);
            case SETCOLORTRANSFER -> {
                var g=procedure(state.pop());var b=procedure(state.pop());var green=procedure(state.pop());var r=procedure(state.pop());
                var tr=tone(r,false);var tg=tone(green,false);var tb=tone(b,false);var tgray=tone(g,false);
                state.graphics.colors().transfer=new ToneMapping.Transfer(tr,tg,tb,tgray);
            }
            case CURRENTCOLORTRANSFER -> {var t=state.graphics.colors().transfer;state.push(t.red.procedure);state.push(t.green.procedure);state.push(t.blue.procedure);state.push(t.gray.procedure);}
            case SETBLACKGENERATION -> state.graphics.colors().black=tone(procedure(state.pop()),false);
            case CURRENTBLACKGENERATION -> state.push(state.graphics.colors().black.procedure);
            case SETUNDERCOLORREMOVAL -> state.graphics.colors().under=tone(procedure(state.pop()),true);
            case CURRENTUNDERCOLORREMOVAL -> state.push(state.graphics.colors().under.procedure);
            case SETOVERPRINT -> state.graphics.colors().overprint=bool(state.pop());
            case CURRENTOVERPRINT -> state.push(state.graphics.colors().overprint);
            case SETOVERPRINTMODE -> state.graphics.colors().overprintMode=bool(state.pop());
            case CURRENTOVERPRINTMODE -> state.push(state.graphics.colors().overprintMode);
            case SETSCREEN -> {Object spot=state.pop(),angle=state.pop(),freq=state.pop();var screen=screen(freq,angle,spot);sampleSpot(screen,state.executionFrames.size());state.graphics.colors().screens=List.of(screen,screen,screen,screen);state.graphics.colors().halftone=null;state.graphics.colors().threshold=null;}
            case CURRENTSCREEN -> {var screen=screens().getLast();state.stack.pushReal(screen.frequency());state.stack.pushReal(screen.angle());state.push(screen.spot());}
            case SETCOLORSCREEN -> {
                var result=new ArrayList<GraphicsState.ColorSetup.Screen>();
                for(int i=0;i<4;i++){Object spot=state.pop(),angle=state.pop(),freq=state.pop();result.add(screen(freq,angle,spot));}
                Collections.reverse(result);state.graphics.colors().screens=List.copyOf(result);state.graphics.colors().halftone=null;state.graphics.colors().threshold=null;
            }
            case CURRENTCOLORSCREEN -> {for(var screen:screens()){state.stack.pushReal(screen.frequency());state.stack.pushReal(screen.angle());state.push(screen.spot());}}
            case SETHALFTONE -> {Object value=state.pop();if(!(value instanceof Dictionary d))throw error("typecheck");setHalftone(d);}
            case CURRENTHALFTONE -> state.push(halftone());
            case FINDCOLORRENDERING -> findColorRendering(depth);
            case SETCOLORRENDERING -> installColorRendering(state.pop());
            case CURRENTCOLORRENDERING -> {
                Object value=state.graphics.colors().rendering;
                state.push(value==null?state.resourceManager.defaultRendering():value);
            }
            case SETCOLORSPACE -> {
                checkColorChange();Object value=state.pop();if(value instanceof List<?> array){
                    state.readable(array);
                    if(array.size()==2&&array.getFirst() instanceof Name n&&n.text().equals("Pattern")){
                        Object base=array.get(1);
                        if(base instanceof List<?> nested&&nested.size()==1){state.readable(nested);base=nested.getFirst();}
                        if(!(base instanceof Name device))throw error("rangecheck: pattern base");
                        try{state.graphics.setPatternSpace(GraphicsState.Space.valueOf(device.text()));}
                        catch(IllegalArgumentException ex){throw error("rangecheck: pattern base");}
                        break;
                    }
                    if(array.size()>1){var definition=customColor(array);double[] defaults=new double[definition.inputs()];if(definition.tint()!=null)Arrays.fill(defaults,1);setCustomColor(definition,defaults);break;}
                    if(array.size()!=1)throw error("rangecheck");value=array.getFirst();
                }
                if(!(value instanceof Name name))throw error("typecheck");
                if(name.text().equals("Pattern")){state.graphics.setPatternSpace(null);break;}
                try{state.graphics.space(GraphicsState.Space.valueOf(name.text()));}catch(IllegalArgumentException ex){throw error("rangecheck: unsupported color space");}
            }
            case CURRENTCOLOR -> {
                if(state.graphics.colors().customSpace instanceof ColorDefinition d){
                    for(double v:state.graphics.colors().customComponents){
                        if(d.lookup()!=null)state.push(v);else state.stack.pushReal(v);
                    }
                    break;
                }
                boolean pattern=state.graphics.patternSpace();
                if(pattern&&state.graphics.pattern()==null){if(!explicit())throw error("undefinedresult");state.push(NullValue.INSTANCE);break;}
                if(!pattern||state.graphics.pattern().uncolored())switch(state.graphics.space()){
                    case DeviceGray -> state.stack.pushReal(state.graphics.gray());
                    case DeviceRGB -> {var c=state.graphics.color();state.stack.pushReal(c.red());state.stack.pushReal(c.green());state.stack.pushReal(c.blue());}
                    case DeviceCMYK -> {for(double component:state.graphics.cmyk())state.stack.pushReal(component);}
                }
                if(pattern)state.push(state.graphics.pattern().definition());
            }
            case SETCOLOR -> {
                checkColorChange();if(state.graphics.colors().customSpace instanceof ColorDefinition d){var values=new double[d.inputs()];for(int j=values.length-1;j>=0;j--)values[j]=state.stack.popNumber();setCustomColor(d,values);break;}
                if(state.graphics.patternSpace()){state.patterns.selectPattern(state.pop());break;}
                popDeviceColor(state.graphics.space());
            }
            case SETCMYKCOLOR -> {checkColorChange();double k=state.stack.popNumber(),y=state.stack.popNumber(),m=state.stack.popNumber(),c=state.stack.popNumber();state.graphics.cmyk(c,m,y,k);}
            case CURRENTRGBCOLOR -> {var color=currentRgb();state.stack.pushReal(color.red());state.stack.pushReal(color.green());state.stack.pushReal(color.blue());}
            case SETGRAY -> {checkColorChange();state.graphics.gray(state.stack.popNumber());}
            case SETHSBCOLOR -> {checkColorChange();
                double v=Math.clamp(state.stack.popNumber(),0,1),s=Math.clamp(state.stack.popNumber(),0,1),h=Math.clamp(state.stack.popNumber(),0,1);
                double sector=(h==1?0:h)*6;
                int i=(int)sector;double f=sector-i,p=v*(1-s),q=v*(1-s*f),t=v*(1-s*(1-f));
                switch(i) {
                    case 0 -> state.graphics.rgb(v,t,p);
                    case 1 -> state.graphics.rgb(q,v,p);
                    case 2 -> state.graphics.rgb(p,v,t);
                    case 3 -> state.graphics.rgb(p,q,v);
                    case 4 -> state.graphics.rgb(t,p,v);
                    default -> state.graphics.rgb(v,p,q);
                }
            }
            case CURRENTHSBCOLOR -> {
                var color=currentRgb();double r=color.red(),g=color.green(),b=color.blue();
                double max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),delta=max-min,h=0;
                if(delta!=0) {
                    h=(PsNumbers.equal(max,r)?(g-b)/delta:PsNumbers.equal(max,g)?2+(b-r)/delta:4+(r-g)/delta)/6;
                    if(h<0) h+=1;
                }
                state.stack.pushReal(h);state.stack.pushReal(max==0?0:delta/max);state.stack.pushReal(max);
            }
            case SETRGBCOLOR -> { checkColorChange();double b=state.stack.popNumber(),g=state.stack.popNumber(),r=state.stack.popNumber();state.graphics.rgb(r,g,b); }
            default -> throw new AssertionError(opcode);
        }
    }
}
