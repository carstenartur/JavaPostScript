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
    private final FunctionReader functions;
    private final Interpreter outer;

    ShadingOperators(State state,Interpreter outer){
        this.state=state;
        this.functions=new FunctionReader(state,outer);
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
                if(array.isEmpty()||array.getFirst() instanceof Name n&&n.text().equals("Indexed"))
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
        boolean invisible=custom!=null&&custom.tint()!=null&&custom.tint().inks().stream().allMatch("None"::equals);
        Background background=null;
        if(!invisible&&target!=null&&d.containsKey("Background")){
            double[] values=state.numberArray(d.get("Background"),components);
            background=new Background(target,paint,space.name(),custom==null?values:state.colors.customAlternate(custom,values));
        }
        if(type>=4){
            var fn=d.containsKey("Function")?functions.read(d.get("Function"),components,1):null;
            int values=fn==null?components:1;
            if(custom!=null&&!invisible){
                if(fn!=null){
                    fn=sampleAlternate(custom,fn,new double[]{fn.domain().get(0),fn.domain().get(1)});
                }else if(values==1&&custom.tint()!=null){
                    // Retain a scalar tint until after mesh interpolation.
                    fn=sampleAlternate(custom,null,new double[]{0,1});
                }
            }
            var inks=new MeshColors(values,fn,custom,invisible);
            if(type>=6)patchShade(d,type,space,inks,background);
            else meshShade(d,type,space,inks,background);
            return;
        }
        var function=functions.read(d.get("Function"),components,type==1?2:1);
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
                if(invisible)return;
                if(custom!=null)function=sampleAlternate(custom,function,domain);
                prepareShading(d,background);
                state.graphics.shade(new ContinuousShading(type,space.name(),List.of(),state.boxed(domain),false,false,function,combined,outer.cmykTransform));return;
            }
            if(type==2&&PsNumbers.equal(coords[0],coords[2])&&PsNumbers.equal(coords[1],coords[3])||type==3&&(coords[2]<0||coords[5]<0||PsNumbers.equal(coords[0],coords[3])&&PsNumbers.equal(coords[1],coords[4])&&PsNumbers.equal(coords[2],coords[5])))throw error("rangecheck");
            if(custom!=null){
                if(invisible)return;
                function=sampleAlternate(custom,function,domain);
            }
            prepareShading(d,background);
            state.graphics.shade(new ContinuousShading(type,space.name(),state.boxed(coords),state.boxed(domain),extend[0],extend[1],function,state.graphics.matrix(),outer.cmykTransform));
        }finally{state.graphics.restoreCheckpoint(saved);}
    }
    // Evaluate while the VM is live. Retained drawings must never execute user procedures.
    private ContinuousShading.Function sampleAlternate(ColorDefinition color,ContinuousShading.Function fn,double[] domain){
        boolean surface=domain.length==4;
        int width=surface?33:513,height=surface?33:1;
        int channels=state.colors.colorComponents(color.alternate());
        int count=width*height*channels;
        if(count>outer.maxImageSamples)throw error("limitcheck: shading samples");
        byte[] data=new byte[count*2];
        var range=new ArrayList<Double>();
        for(int i=0;i<channels;i++){range.add(0.0);range.add(1.0);}
        double[] input=new double[color.inputs()];
        int offset=0;
        for(int row=0;row<height;row++){
            double y=surface?domain[2]+(domain[3]-domain[2])*row/(height-1):0;
            for(int col=0;col<width;col++){
                state.tick();
                double x=domain[0]+(domain[1]-domain[0])*col/(width-1);
                if(fn==null)input[0]=x;
                else for(int j=0;j<input.length;j++)input[j]=surface?fn.component(x,y,j):fn.component(x,j);
                for(double component:state.colors.customAlternate(color,input)){
                    int sample=(int)Math.round(Math.clamp(component,0,1)*65535);
                    data[offset++]=(byte)(sample>>>8);
                    data[offset++]=(byte)sample;
                }
            }
        }
        if(surface)return new ContinuousShading.SampledGrid(state.boxed(domain),range,width,height,16,
                List.of(0.0,width-1.0,0.0,height-1.0),range,data);
        return new ContinuousShading.Sampled(state.boxed(domain),range,width,16,List.of(0.0,width-1.0),range,data);
    }

    private record MeshColors(int values,ContinuousShading.Function function,ColorDefinition custom,boolean invisible){
        List<Double> vertex(State state,List<Double> input){
            if(invisible||function!=null)return input;
            if(custom!=null){
                double[] raw=new double[values];
                for(int i=0;i<values;i++)raw[i]=input.get(i);
                input=state.boxed(state.colors.customAlternate(custom,raw));
            }
            var output=new ArrayList<Double>(input.size());
            for(double value:input)output.add(Math.clamp(value,0,1));
            return output;
        }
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
    private void patchShade(Dictionary d,int type,GraphicsState.Space space,MeshColors inks,Background background){
        int values=inks.values();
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
                    channels.add(v);
                }colors.add(inks.vertex(state,channels));
            }
            if(array==null)at=(at+7)&~7L;
            patches.add(new PatchShading.Patch(control,colors));
        }
        if(patches.isEmpty()||inks.invisible())return;
        var saved=state.graphics.checkpoint();
        try{
            prepareShading(d,background);
            state.graphics.shade(new PatchShading(type,space.name(),patches,inks.function(),state.graphics.matrix(),outer.cmykTransform));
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
    private void meshShade(Dictionary d,int type,GraphicsState.Space space,MeshColors inks,Background background){
        int values=inks.values();
        var input=new ArrayList<MeshPoint>();Object source=d.get("DataSource");
        int max=Math.min(outer.limit,100000);
        if(source instanceof List<?> list){
            state.readable(list);int stride=(type==4?3:2)+values;
            if(list.size()%stride!=0||list.size()/stride>max)throw error("rangecheck: mesh vertices");
            for(int i=0;i<list.size();){
                state.tick();int flag=type==4?integer(list.get(i++)):0;
                double x=number(list.get(i++)),y=number(list.get(i++));
                var channels=new ArrayList<Double>();for(int j=0;j<values;j++){double v=number(list.get(i++));channels.add(v);}
                input.add(new MeshPoint(flag,new MeshShading.Vertex(x,y,inks.vertex(state,channels))));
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
                var channels=new ArrayList<Double>();for(int j=0;j<values;j++){double v=meshDecode(meshBits(bytes,offset,bv),bv,decode[4+2*j],decode[5+2*j]);channels.add(v);offset+=bv;}
                input.add(new MeshPoint(flag,new MeshShading.Vertex(x,y,inks.vertex(state,channels))));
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
        if(triangles.isEmpty()||inks.invisible())return;
        var saved=state.graphics.checkpoint();
        try{
            prepareShading(d,background);
            state.graphics.shade(new MeshShading(space.name(),triangles,inks.function(),state.graphics.matrix(),outer.cmykTransform));
        }finally{state.graphics.restoreCheckpoint(saved);}
    }
    long meshBits(byte[] data,long offset,int count){
        long v=0;for(int i=0;i<count;i++){long pos=offset+i;v=(v<<1)|((data[(int)(pos>>>3)]>>>(7-(int)(pos&7)))&1);}return v;
    }
    double meshDecode(long value,int bits,double lo,double hi){return finite(lo+(hi-lo)*value/(double)((1L<<bits)-1));}
}
