package io.github.carstenartur.postscript;

import java.util.*;
import static io.github.carstenartur.postscript.PatternOperators.required;
import io.github.carstenartur.postscript.ColorOperators.ColorDefinition;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Shading dictionaries, gradient functions and mesh construction (PLRM §4.9.3). */
final class ShadingOperators {
    private final State state;
    private final Interpreter outer;

    ShadingOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    private record Background(List<GraphicsModel.Segment> target,GraphicsModel.Paint paint,String space,double[] values){}

    void shade(Dictionary d){shade(d,null,null);}
    void shade(Dictionary d,List<GraphicsModel.Segment> target,GraphicsModel.Paint paint){
        state.colors.checkColorChange();state.readable(d);
        int type=state.parameterInt(required(d,"ShadingType"),1,7);
        if(d.containsKey("AntiAlias"))bool(d.get("AntiAlias"));
        if(type<=3)required(d,"Function");
        else required(d,"DataSource");
        Object spaceValue=required(d,"ColorSpace");
        ColorDefinition custom=null;
        if(spaceValue instanceof List<?> array){
            state.readable(array);
            if(array.size()==1)spaceValue=array.getFirst();
            else{
                if(array.isEmpty()||type!=2&&type!=3||array.getFirst() instanceof Name n&&n.text().equals("Indexed"))
                    throw error("rangecheck: shading color space");
                custom=state.colors.customColor(array);
                spaceValue=new Name(custom.alternate());
            }
        }
        if(!(spaceValue instanceof Name name))throw error("typecheck");
        GraphicsState.Space space;
        try{space=GraphicsState.Space.valueOf(name.text());}
        catch(IllegalArgumentException ex){throw error("rangecheck: shading color space");}
        int components=custom==null?state.colors.colorComponents(space.name()):custom.inputs();
        Background background=null;
        if(target!=null&&d.containsKey("Background")){
            double[] values=state.numberArray(d.get("Background"),components);
            background=new Background(target,paint,space.name(),custom==null?values:state.colors.customAlternate(custom,values));
        }
        if(type>=4){
            var fn=d.containsKey("Function")?shadingFunction(d.get("Function"),components,1,0):null;
            int values=fn==null?components:1;
            if(type>=6)patchShade(d,type,space,values,fn,background);
            else meshShade(d,type,space,values,fn,background);
            return;
        }
        var function=shadingFunction(d.get("Function"),components,type==1?2:1,0);
        double[] domain=d.containsKey("Domain")?state.numberArray(d.get("Domain"),type==1?4:2):type==1?new double[]{0,1,0,1}:new double[]{0,1};
        for(int k=0;k<domain.length;k+=2)if(domain[k]>=domain[k+1])throw error("rangecheck");
        boolean[] extend={false,false};
        if(type!=1&&d.containsKey("Extend")){state.readable(d.get("Extend"));if(!(d.get("Extend") instanceof List<?> list)||list.size()!=2)throw error("typecheck");extend[0]=bool(list.get(0));extend[1]=bool(list.get(1));}
        double[] coords=type==1?new double[0]:state.numberArray(required(d,"Coords"),type==2?4:6);
        var saved=state.graphics.checkpoint();
        try{
            var bounds=state.graphics.clipBounds();
            if(bounds[0]>=bounds[2]||bounds[1]>=bounds[3])return;
            if(type==1){
                var matrix=d.containsKey("Matrix")?state.matrix(d.get("Matrix")):GraphicsModel.Matrix.identity();
                var combined=state.graphics.matrix().concat(matrix);
                double det=combined.a()*combined.d()-combined.b()*combined.c();
                if(det==0||!Double.isFinite(det))throw error("undefinedresult: shading matrix");
                prepareShading(d,background);
                state.graphics.shade(new ContinuousShading(type,space.name(),List.of(),state.boxed(domain),false,false,function,combined,outer.cmykTransform));return;
            }
            if(type==2&&PsNumbers.equal(coords[0],coords[2])&&PsNumbers.equal(coords[1],coords[3])||type==3&&(coords[2]<0||coords[5]<0||PsNumbers.equal(coords[0],coords[3])&&PsNumbers.equal(coords[1],coords[4])&&PsNumbers.equal(coords[2],coords[5])))throw error("rangecheck");
            if(custom!=null){
                if(custom.tint()!=null&&custom.tint().inks().stream().allMatch("None"::equals))return;
                function=sampleAlternate(custom,function,domain);
            }
            prepareShading(d,background);
            state.graphics.shade(new ContinuousShading(type,space.name(),state.boxed(coords),state.boxed(domain),extend[0],extend[1],function,state.graphics.matrix(),outer.cmykTransform));
        }finally{state.graphics.restoreCheckpoint(saved);}
    }
    // Evaluate while the VM is live. Retained drawings must never execute user procedures.
    private ContinuousShading.Function sampleAlternate(ColorDefinition color,ContinuousShading.Function fn,double[] domain){
        int count=513,channels=state.colors.colorComponents(color.alternate());
        if(count*channels>outer.maxImageSamples)throw error("limitcheck: shading samples");
        byte[] data=new byte[count*channels*2];
        var range=new ArrayList<Double>();
        for(int i=0;i<channels;i++){range.add(0.0);range.add(1.0);}
        double[] input=new double[color.inputs()];
        int offset=0;
        for(int i=0;i<count;i++){
            state.tick();
            double t=domain[0]+(domain[1]-domain[0])*i/(count-1);
            for(int j=0;j<input.length;j++)input[j]=fn.component(t,j);
            for(double component:state.colors.customAlternate(color,input)){
                int sample=(int)Math.round(Math.clamp(component,0,1)*65535);
                data[offset++]=(byte)(sample>>>8);
                data[offset++]=(byte)sample;
            }
        }
        return new ContinuousShading.Sampled(state.boxed(domain),range,count,16,List.of(0.0,count-1.0),range,data);
    }

    private static void validateMeshPrecision(int coordinate,int component,int flag,boolean flagged,String kind){
        if(!validSampleBits(coordinate)&&coordinate!=24&&coordinate!=32||
                !validSampleBits(component)||flagged&&flag!=2&&flag!=4&&flag!=8)
            throw error("rangecheck: "+kind+" precision");
    }
    private static boolean validSampleBits(int bits){
        return switch(bits){case 1,2,4,8,12,16 -> true;default -> false;};
    }
    private byte[] meshData(Object source,String kind,String sourceLabel){
        int maximum=Math.min(outer.maxImageSamples,outer.limit);
        if(state.streams.isFile(source)){
            var data=new java.io.ByteArrayOutputStream();
            for(int b;(b=state.streams.readFile(source))>=0;){
                state.tick();
                if(data.size()>=maximum)throw error("limitcheck: "+kind+" data");
                data.write(b);
            }
            return data.toByteArray();
        }
        if(!(source instanceof PsString||source instanceof String))throw error("typecheck: "+sourceLabel);
        String text=state.textOperand(source);
        if(text.length()>maximum)throw error("limitcheck: "+kind+" data");
        byte[] data=new byte[text.length()];
        for(int i=0;i<data.length;i++){state.tick();data[i]=(byte)text.charAt(i);}
        return data;
    }
    void patchShade(Dictionary d,int type,GraphicsState.Space space,int values,ContinuousShading.Function fn,Background background){
        int points=type==6?12:16;
        Object source=d.get("DataSource");List<?> array=source instanceof List<?> list?list:null;
        byte[] binary=null;int bc=0,bv=0,bf=0;double[] decode=null;
        if(array!=null)state.readable(array);
        else{
            bc=integer(d.get("BitsPerCoordinate"));bv=integer(d.get("BitsPerComponent"));bf=integer(d.get("BitsPerFlag"));
            validateMeshPrecision(bc,bv,bf,true,"patch");
            decode=state.numberArray(d.get("Decode"),4+2*values);
            binary=meshData(source,"patch","patch source");
        }
        var patches=new ArrayList<PatchShading.Patch>();long at=0, end=array!=null?array.size():(long)binary.length*8;
        while(at<end){
            state.tick();if(patches.size()>=Math.min(outer.limit,4096))throw error("limitcheck: patch count");
            if(array==null&&end-at<bf)throw error("rangecheck: patch flag");
            int flag=array!=null?integer(array.get((int)at++)):(int)meshBits(binary,at,bf);
            if(array==null)at+=bf;
            if(flag<0||flag>3||flag!=0&&patches.isEmpty())throw error("rangecheck: patch flag");
            var control=new ArrayList<GraphicsModel.Point>();var colors=new ArrayList<List<Double>>();
            if(flag!=0){
                var last=patches.getLast();
                for(int i=0;i<4;i++)control.add(last.points().get((flag*3+i)%12));
                colors.add(last.colors().get(flag));colors.add(last.colors().get((flag+1)%4));
            }
            long needed=array!=null?2L*(points-control.size())+(4L-colors.size())*values:2L*bc*(points-control.size())+(4L-colors.size())*values*bv;
            if(needed>end-at)throw error("rangecheck: incomplete patch");
            while(control.size()<points){
                state.tick();double x,y;
                if(array!=null){x=number(array.get((int)at++));y=number(array.get((int)at++));}
                else{x=meshDecode(meshBits(binary,at,bc),bc,decode[0],decode[1]);at+=bc;y=meshDecode(meshBits(binary,at,bc),bc,decode[2],decode[3]);at+=bc;}
                control.add(new GraphicsModel.Point(x,y));
            }
            while(colors.size()<4){
                var channels=new ArrayList<Double>();for(int j=0;j<values;j++){
                    double v;if(array!=null)v=number(array.get((int)at++));else{v=meshDecode(meshBits(binary,at,bv),bv,decode[4+2*j],decode[5+2*j]);at+=bv;}
                    channels.add(fn==null?Math.clamp(v,0,1):v);
                }colors.add(channels);
            }
            if(array==null)at=(at+7)&~7L;
            patches.add(new PatchShading.Patch(control,colors));
        }
        if(patches.isEmpty())return;
        var saved=state.graphics.checkpoint();
        try{
            prepareShading(d,background);
            state.graphics.shade(new PatchShading(type,space.name(),patches,fn,state.graphics.matrix(),outer.cmykTransform));
        }finally{state.graphics.restoreCheckpoint(saved);}
    }
    private void prepareShading(Dictionary d,Background background){
        state.graphics.clearPattern();
        if(d.containsKey("BBox")){
            double[] b=state.numberArray(d.get("BBox"),4);
            if(b[2]<b[0]||b[3]<b[1])throw error("rangecheck");
            state.graphics.rectClip(new double[]{b[0],b[1],b[2]-b[0],b[3]-b[1]});
        }
        // Background applies only inside a shading pattern. Direct shfill ignores it.
        if(background!=null){
            state.colors.alternateColor(background.space(),background.values());
            state.graphics.rectPaint(background.target(),background.paint());
        }
    }
    record MeshPoint(int flag,MeshShading.Vertex vertex){}
    void meshShade(Dictionary d,int type,GraphicsState.Space space,int values,ContinuousShading.Function fn,Background background){
        var input=new ArrayList<MeshPoint>();Object source=d.get("DataSource");
        int max=Math.min(outer.limit,100000);
        if(source instanceof List<?> list){
            state.readable(list);int stride=(type==4?3:2)+values;
            if(list.size()%stride!=0||list.size()/stride>max)throw error("rangecheck: mesh vertices");
            for(int i=0;i<list.size();){
                state.tick();int flag=type==4?integer(list.get(i++)):0;
                double x=number(list.get(i++)),y=number(list.get(i++));
                var channels=new ArrayList<Double>();for(int j=0;j<values;j++){double v=number(list.get(i++));channels.add(fn==null?Math.clamp(v,0,1):v);}
                input.add(new MeshPoint(flag,new MeshShading.Vertex(x,y,channels)));
            }
        }else{
            int bc=integer(d.get("BitsPerCoordinate")),bv=integer(d.get("BitsPerComponent")),bf=type==4?integer(d.get("BitsPerFlag")):0;
            validateMeshPrecision(bc,bv,bf,type==4,"mesh");
            double[] decode=state.numberArray(d.get("Decode"),4+2*values);
            byte[] bytes=meshData(source,"mesh","mesh data source");
            int stride=(bf+2*bc+values*bv+7)/8;
            if(bytes.length%stride!=0||bytes.length/stride>max)throw error("rangecheck: mesh data length");
            for(int at=0;at<bytes.length;at+=stride){
                state.tick();long offset=(long)at*8;int flag=type==4?(int)meshBits(bytes,offset,bf):0;offset+=bf;
                double x=meshDecode(meshBits(bytes,offset,bc),bc,decode[0],decode[1]);offset+=bc;
                double y=meshDecode(meshBits(bytes,offset,bc),bc,decode[2],decode[3]);offset+=bc;
                var channels=new ArrayList<Double>();for(int j=0;j<values;j++){double v=meshDecode(meshBits(bytes,offset,bv),bv,decode[4+2*j],decode[5+2*j]);channels.add(fn==null?Math.clamp(v,0,1):v);offset+=bv;}
                input.add(new MeshPoint(flag,new MeshShading.Vertex(x,y,channels)));
            }
        }
        var triangles=new ArrayList<MeshShading.Triangle>();
        if(type==4){
            MeshShading.Vertex a=null,b=null,c=null;
            for(int i=0;i<input.size();){
                state.tick();var point=input.get(i++);
                if(point.flag()==0){
                    if(i+1>=input.size())throw error("rangecheck: incomplete mesh triangle");
                    a=point.vertex();b=input.get(i++).vertex();c=input.get(i++).vertex();
                }else if(a!=null&&point.flag()==1){a=b;b=c;c=point.vertex();}
                else if(a!=null&&point.flag()==2){b=c;c=point.vertex();}
                else throw error("rangecheck: mesh flag");
                triangles.add(new MeshShading.Triangle(a,b,c));
            }
        }else{
            int columns=integer(d.get("VerticesPerRow"));
            if(columns<2||input.size()%columns!=0||input.size()/columns<2)throw error("rangecheck: mesh rows");
            for(int j=0;j<input.size()/columns-1;j++)for(int i=0;i<columns-1;i++){
                state.tick();int n=j*columns+i;var a=input.get(n).vertex();var b=input.get(n+1).vertex();var c=input.get(n+columns).vertex();var e=input.get(n+columns+1).vertex();
                if(triangles.size()>max-2)throw error("limitcheck: mesh triangles");
                triangles.add(new MeshShading.Triangle(a,b,c));triangles.add(new MeshShading.Triangle(b,c,e));
            }
        }
        if(triangles.isEmpty())return;
        var saved=state.graphics.checkpoint();
        try{
            prepareShading(d,background);
            state.graphics.shade(new MeshShading(space.name(),triangles,fn,state.graphics.matrix(),outer.cmykTransform));
        }finally{state.graphics.restoreCheckpoint(saved);}
    }
    long meshBits(byte[] data,long offset,int count){
        long v=0;for(int i=0;i<count;i++){long pos=offset+i;v=(v<<1)|((data[(int)(pos>>>3)]>>>(7-(int)(pos&7)))&1);}return v;
    }
    double meshDecode(long value,int bits,double lo,double hi){return finite(lo+(hi-lo)*value/(double)((1L<<bits)-1));}
    ContinuousShading.Function shadingFunction(Object value,int components,int inputs,int depth){
        state.tick();if(depth>8)throw error("limitcheck: shading function nesting");
        if(value instanceof List<?> list){
            state.readable(list);
            if(depth!=0||list.size()!=components)throw error("rangecheck: function channels");
            var channels=new ArrayList<ContinuousShading.Function>();
            for(var entry:list){
                if(!(entry instanceof Dictionary))throw error("typecheck");
                var channel=shadingFunction(entry,1,inputs,depth+1);
                if(!channels.isEmpty()&&!channel.domain().equals(channels.getFirst().domain()))throw error("rangecheck: function channel domains");
                channels.add(channel);
            }
            return new ContinuousShading.Channels(channels.getFirst().domain(),channels);
        }
        if(!(value instanceof Dictionary d))throw error("typecheck");
        state.readable(d);
        int type=integer(required(d,"FunctionType"));
        double[] domain=state.numberArray(d.get("Domain"),inputs*2);
        for(int i=0;i<domain.length;i+=2)if(domain[i]>=domain[i+1])throw error("rangecheck");
        double[] range=d.containsKey("Range")?state.numberArray(d.get("Range"),components*2):new double[0];
        for(int i=0;i<range.length;i+=2)if(range[i]>range[i+1])throw error("rangecheck");
        if(type==0){
            if(range.length==0)throw error("rangecheck: sampled function range");
            double[] sizes=state.numberArray(d.get("Size"),inputs);
            int n=integer(sizes[0]),m=inputs==2?integer(sizes[1]):1,bits=integer(d.get("BitsPerSample"));
            if(n<1||n>65536||m<1||m>65536||!ContinuousShading.samplePrecision(bits))throw error("rangecheck");
            if(integer(d.getOrDefault("Order",1.0))!=1)throw error("unsupported: sampled function order");
            double[] encode=d.containsKey("Encode")?state.numberArray(d.get("Encode"),inputs*2):inputs==1?new double[]{0,n-1}:new double[]{0,n-1,0,m-1};
            double[] decode=d.containsKey("Decode")?state.numberArray(d.get("Decode"),components*2):range;
            long length=((long)n*m*components*bits+7)/8;
            if(length>outer.maxImageSamples||length>outer.limit)throw error("limitcheck: function samples");
            Object source=d.get("DataSource");if(!(source instanceof String||source instanceof PsString||state.streams.isFile(source)))throw error("typecheck: function data source");
            byte[] data=new byte[(int)length];state.images.readSamples(source,depth,data);
            return inputs==1?new ContinuousShading.Sampled(state.boxed(domain),state.boxed(range),n,bits,state.boxed(encode),state.boxed(decode),data):new ContinuousShading.SampledGrid(state.boxed(domain),state.boxed(range),n,m,bits,state.boxed(encode),state.boxed(decode),data);
        }
        if(type==4){
            if(range.length==0)throw error("rangecheck: calculator range");
            return new CalculatorFunction(state.boxed(domain),state.boxed(range),state.calculatorBlock(procedure(d.get("Function")),0,new int[]{0}));
        }
        if(inputs!=1)throw error("unsupported: multidimensional shading function");
        if(type==2){
            double[] c0=d.containsKey("C0")?state.numberArray(d.get("C0"),components):new double[]{0};
            double[] c1=d.containsKey("C1")?state.numberArray(d.get("C1"),components):new double[]{1};
            double n=number(d.get("N"));
            if(c0.length!=components||c1.length!=components||n<=0||domain[0]<0&&!PsNumbers.integral(n)||!Double.isFinite(Math.pow(domain[0],n))||!Double.isFinite(Math.pow(domain[1],n)))throw error("rangecheck");
            return new ContinuousShading.Exponential(state.boxed(domain),state.boxed(range),state.boxed(c0),state.boxed(c1),n);
        }
        if(type==3){
            if(!(d.get("Functions") instanceof List<?> functions)||functions.isEmpty()||functions.size()>64)throw error("rangecheck");
            state.readable(functions);
            double[] bounds=state.numberArray(d.get("Bounds"),functions.size()-1),encode=state.numberArray(d.get("Encode"),2*functions.size());
            double previous=domain[0];for(double b:bounds){if(b<=previous||b>=domain[1])throw error("rangecheck");previous=b;}
            var parsed=new ArrayList<ContinuousShading.Function>();for(var child:functions)parsed.add(shadingFunction(child,components,inputs,depth+1));
            return new ContinuousShading.Stitching(state.boxed(domain),state.boxed(range),parsed,state.boxed(bounds),state.boxed(encode));
        }
        throw error("rangecheck: shading function type");
    }

}
