package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.ColorOperators.ColorDefinition;
import java.util.*;
import io.github.carstenartur.postscript.Interpreter.State;
import static io.github.carstenartur.postscript.Interpreter.State.*;
import static io.github.carstenartur.postscript.Interpreter.*;
import io.github.carstenartur.postscript.Interpreter.Dictionary;

/** Image dictionaries, data sources and raster painting for one job (PLRM §4.10). */
final class ImageOperators {
    private final State state;
    private final Interpreter outer;

    ImageOperators(State state,Interpreter outer){
        this.state=state;
        this.outer=outer;
    }

    private boolean explicit(){return outer.languageLevel!=LanguageLevel.COMPATIBILITY;}

    private void checkSources(List<?> sources,int bits){
        if(!explicit())return;
        if(bits==16||bits==12&&outer.languageLevel==LanguageLevel.LEVEL_1)throw error("rangecheck");
        int length=-1;
        Object first=sources.getFirst();
        for(var source:sources){
            if((source instanceof Procedure)!=(first instanceof Procedure)
                    ||state.streams.isFile(source)!=state.streams.isFile(first))throw error("typecheck");
            if(source instanceof Procedure proc){
                if(state.noAccessObjects.contains(proc))throw error("invalidaccess");
                continue;
            }
            if(outer.languageLevel==LanguageLevel.LEVEL_1)throw error("typecheck");
            if(state.streams.isFile(source)){FileView.forReading(source);continue;}
            state.readable(source);
            int size;
            if(source instanceof PsString str)size=str.length();
            else if(source instanceof String text)size=text.length();
            else throw error("typecheck");
            if(length!=-1&&size!=length)throw error("rangecheck: unequal image planes");
            length=size;
        }
    }

    private void rasterImage(RasterImage.Format format,int depth){
        Object source=state.pop();
        if(source instanceof Dictionary dictionary){
            if(outer.languageLevel==LanguageLevel.LEVEL_1)throw error("typecheck");
            dictionaryImage(dictionary,format==RasterImage.Format.MASK8,depth);return;}
        var m=state.matrix(state.pop());
        boolean mask=format==RasterImage.Format.MASK8;
        boolean polarity=!mask||bool(state.pop());
        int bits=mask?1:integer(state.pop()),height=state.size(state.pop()),width=state.size(state.pop());
        double[] decode=null;
        if(!polarity)decode=new double[]{1,0};
        rasterImage(format,width,height,bits,m,List.of(source),false,decode,depth,false);
    }
    private RasterImage.Format imageFormat(){if(state.graphics.patternSpace())throw error("unsupported: image in Pattern color space");return switch(state.graphics.space()){
        case DeviceGray -> RasterImage.Format.GRAY8;
        case DeviceRGB -> RasterImage.Format.RGB8;
        case DeviceCMYK -> RasterImage.Format.CMYK8;
    };}
    private ExplicitImageMask explicitMask(Dictionary mask,int interleave,int bits,int width,int height,GraphicsModel.Matrix placement,int depth){
        state.readable(mask);
        requireKeys(mask,"ImageType","Width","Height","BitsPerComponent","ImageMatrix","Decode");
        if(integer(mask.get("ImageType"))!=1||integer(mask.get("BitsPerComponent"))!=(interleave==1?bits:1)||
                bool(mask.getOrDefault("MultipleDataSources",false)))
            throw error("rangecheck: expected an aligned mask");
        var pair=state.numberArray(mask.get("Decode"),2);
        if(!(pair[0]==0&&pair[1]==1||pair[0]==1&&pair[1]==0))throw error("rangecheck: mask Decode");
        if(mask.containsKey("DataSource")!=(interleave==3))throw error("rangecheck: mask DataSource");
        java.util.function.IntSupplier separate=null;
        if(interleave==3){
            var input=new ImageInput(mask.get("DataSource"),depth);
            separate=()->input.maskByte(pair[0]==1);
        }
        var result=new ExplicitImageMask(interleave,separate,pair[0]==1,
                state.size(mask.get("Width")),state.size(mask.get("Height")),bool(mask.getOrDefault("Interpolate",false))&&outer.maskSampling==MaskSampling.HONOR_HINT);
        result.validate(width,height,placement,state.matrix(mask.get("ImageMatrix")));
        return result;
    }
    private void requireKeys(Dictionary dict,String... keys){
        if(explicit())for(String key:keys)if(!dict.containsKey(key))throw error("undefined: "+key);
    }

    private void dictionaryImage(Dictionary dictionary,boolean mask,int depth){
        state.readable(dictionary);
        requireKeys(dictionary,"ImageType");
        int type=integer(dictionary.get("ImageType"));
        if(outer.languageLevel==LanguageLevel.LEVEL_2&&type!=1)throw error("rangecheck");
        Dictionary stencil=null;int interleave=0;
        if(type==3&&!mask){
            requireKeys(dictionary,"InterleaveType","DataDict","MaskDict");
            interleave=state.parameterInt(dictionary.get("InterleaveType"),1,3);
            if(!(dictionary.get("DataDict") instanceof Dictionary data)||
                    !(dictionary.get("MaskDict") instanceof Dictionary alpha))throw error("typecheck");
            state.readable(data);
            requireKeys(data,"ImageType");
            if(integer(data.get("ImageType"))!=1)throw error("rangecheck: DataDict");
            dictionary=data;
            stencil=alpha;
            type=1;
        }
        if(type!=1&&(type!=4||mask))throw error("rangecheck: unsupported ImageType");
        requireKeys(dictionary,"Width","Height","BitsPerComponent","ImageMatrix","DataSource","Decode");
        if(type==4)requireKeys(dictionary,"MaskColor");
        ColorDefinition custom=!mask&&state.graphics.colors().customSpace instanceof ColorDefinition c?c:null;
        var format=mask?RasterImage.Format.MASK8:imageFormat();
        int components=custom==null?format.components():custom.inputs();
        int width=state.size(dictionary.get("Width")),height=state.size(dictionary.get("Height")),bits=integer(dictionary.get("BitsPerComponent"));
        if(mask&&bits!=1)throw error("rangecheck");
        boolean interpolate=bool(dictionary.getOrDefault("Interpolate",false));
        boolean multiple=bool(dictionary.getOrDefault("MultipleDataSources",false));
        if(mask&&multiple)throw error("rangecheck");
        if(!(dictionary.get("Decode") instanceof List<?> values)||values.size()!=components*2)throw error("rangecheck");
        state.readable(values);
        double[] decode=new double[values.size()];
        for(int index=0;index<decode.length;index++)decode[index]=number(values.get(index));
        if(mask){
            if(!((decode[0]==0&&decode[1]==1)||(decode[0]==1&&decode[1]==0)))throw error("rangecheck");
            decode[0]=1-decode[0];decode[1]=1-decode[1];
        }
        Object source=dictionary.get("DataSource");
        List<?> sources;
        if(multiple){if(!(source instanceof List<?> list)||list.size()!=components)throw error("rangecheck");state.readable(list);sources=list;}
        else {if(source==null)throw error("typecheck");sources=List.of(source);}
        var m=state.matrix(dictionary.get("ImageMatrix"));
        ImageColorKey key=null;
        if(type==4){
            if(!(dictionary.get("MaskColor") instanceof List<?> entries))throw error("typecheck: MaskColor");
            state.readable(entries);
            if(entries.size()!=components&&entries.size()!=2*components)throw error("rangecheck: MaskColor");
            int[] keys=new int[entries.size()];
            for(int j=0;j<keys.length;j++)keys[j]=integer(entries.get(j));
            key=new ImageColorKey(components,bits,keys);
        }
        if(stencil!=null&&multiple&&interleave!=3)throw error("rangecheck: interleaved data sources");
        var alpha=stencil==null?null:explicitMask(stencil,interleave,bits,width,height,m,depth);
        if(custom!=null||key!=null||alpha!=null)customImage(custom,format,key,alpha,width,height,bits,m,sources,multiple,decode,depth,interpolate);
        else rasterImage(format,width,height,bits,m,sources,multiple,decode,depth,interpolate);
    }
    private void customImage(ColorDefinition custom,RasterImage.Format format,ImageColorKey key,ExplicitImageMask alpha,int width,int height,int bits,GraphicsModel.Matrix m,List<?> sources,boolean multiple,double[] decode,int depth,boolean interpolate){
        String alternate=custom==null?switch(format){
            case GRAY8->"DeviceGray";case RGB8->"DeviceRGB";case CMYK8->"DeviceCMYK";default->throw error("rangecheck");
        }:custom.alternate();
        int components=custom==null?format.components():custom.inputs();
        checkSources(sources,bits);
        var inputs=new ArrayList<java.util.function.IntSupplier>();
        for(var input:planes(sources,depth))inputs.add(input::next);
        var decoder=new ColorImageDecoder(outer.limit,outer.maxImagePixels,outer.maxImageSamples,outer.cmykTransform,state::tick);
        var previous=state.colors.imageFunctions;
        state.colors.imageFunctions=custom!=null&&custom.usesCie()?new IdentityHashMap<>():null;
        try{
            var raster=decoder.decode(components,alternate,key,alpha,width,height,bits,m,state.graphics.matrix(),inputs,multiple,
                    decode,custom==null?null:values->state.colors.customAlternate(custom,values),interpolate);
            if(raster!=null&&!state.graphics.colors().noInk)state.graphics.image(raster);
        }finally{state.colors.imageFunctions=previous;}
    }
    private void colorImage(int depth){
        int components=integer(state.pop());boolean multiple=bool(state.pop());
        var format=switch(components){case 1 -> RasterImage.Format.GRAY8;case 3 -> RasterImage.Format.RGB8;case 4 -> RasterImage.Format.CMYK8;default -> throw error("rangecheck");};
        var sources=new ArrayList<Object>();
        for(int i=0;i<(multiple?components:1);i++)sources.addFirst(state.pop());
        var m=state.matrix(state.pop());int bits=integer(state.pop()),height=state.size(state.pop()),width=state.size(state.pop());
        rasterImage(format,width,height,bits,m,sources,multiple,null,depth,false);
    }
    private void rasterImage(RasterImage.Format format,int width,int height,int bits,GraphicsModel.Matrix m,List<?> sources,boolean multiple,double[] decode,int depth,boolean interpolate){
        int components=format.components();
        ImageSamples.validate(bits);
        checkSources(sources,bits);
        boolean identity=ImageSamples.identity(decode);
        if((bits>8||!identity)&&format==RasterImage.Format.CMYK8&&outer.cmykTransform!=null){
            // Apply the host transform before 8-bit output quantization.
            customImage(null,format,null,null,width,height,bits,m,sources,multiple,
                    decode==null?new double[]{0,1,0,1,0,1,0,1}:decode,depth,interpolate);
            return;
        }
        long pixels=(long)width*height;
        if(width==0||height==0||pixels>outer.maxImageSamples/components||pixels>outer.maxImagePixels)throw error("limitcheck");
        long count=pixels*components;
        int perSource=multiple?1:components;
        long rowBytes=((long)width*perSource*bits+7)/8;
        long encodedLength=rowBytes*height*sources.size();
        if(encodedLength>outer.maxImageSamples)throw error("limitcheck");
        var placement=state.graphics.matrix().concat(m.inverse());
        byte[] samples=new byte[(int)count];
        // A short file or an empty callback ends the image. Keep the
        // original placement and omit any incomplete final scanline.
        int y=0;
        try{
            if(bits==8&&!multiple&&!explicit()){
                new ImageInput(sources.getFirst(),depth).copy8(samples);
                if(!identity)ImageSamples.remap(samples,decode,components);
            }else if(bits==8&&multiple&&identity&&!explicit()){
                var planes=new ImageInput[components];
                for(int c=0;c<components;c++)planes[c]=new ImageInput(sources.get(c),depth);
                for(;y<height;y++)for(int c=0;c<components;c++)
                    planes[c].copyPlane(samples,y*width*components+c,width,components);
            }else if(bits==1&&!multiple&&components==1){
                var input=new ImageInput(sources.getFirst(),depth);
                int zero=identity?0:(int)Math.round(Math.clamp(decode[0],0,1)*255);
                int one=identity?255:(int)Math.round(Math.clamp(decode[1],0,1)*255);
                for(int at=0;y<height;y++){
                    for(int x=0;x<width;){
                        state.tick();
                        int packed=input.next();
                        int n=Math.min(8,width-x);
                        if(state.remaining<n-1)throw error("execution limit");
                        state.remaining-=n-1;
                        for(int j=0;j<n;j++)samples[at++]=(byte)((packed&(128>>j))==0?zero:one);
                        x+=n;
                    }
                }
            }else{
                var inputs=new ArrayList<ImageSamples>(sources.size());
                for(var plane:planes(sources,depth))inputs.add(new ImageSamples(plane::next,bits));
                int max=(1<<bits)-1;
                for(;y<height;y++){
                    for(var input:inputs)input.beginRow();
                    for(int x=0;x<width*perSource;x++){
                        if(multiple&&bits==12)for(var plane:inputs)plane.prefetch();
                        for(int channel=0;channel<inputs.size();channel++){
                            var encoded=inputs.get(channel);
                            state.tick();
                            int value=encoded.next();
                            int component=multiple?channel:x%components;
                            int index=multiple?(y*width+x)*components+channel:y*width*components+x;
                            if(identity)samples[index]=(byte)((value*255+max/2)/max);
                            else{
                                double fraction=(double)value/max;
                                double adjusted=(1-fraction)*decode[component*2]+fraction*decode[component*2+1];
                                samples[index]=(byte)Math.round(Math.clamp(adjusted,0,1)*255);
                            }
                        }
                    }
                }
            }
        }catch(ImageSamples.EndOfData end){
            if(y==0)return;
            height=y;
            pixels=(long)width*y;
            samples=Arrays.copyOf(samples,(int)pixels*components);
        }
        if(format==RasterImage.Format.CMYK8&&outer.cmykTransform!=null){
            byte[] rgb=new byte[(int)pixels*3];
            for(int at=0,to=0;at<samples.length;at+=4,to+=3){
                state.tick();
                var color=CmykColorTransform.convert(outer.cmykTransform,Byte.toUnsignedInt(samples[at])/255.0,
                        Byte.toUnsignedInt(samples[at+1])/255.0,Byte.toUnsignedInt(samples[at+2])/255.0,Byte.toUnsignedInt(samples[at+3])/255.0);
                rgb[to]=(byte)Math.round(color.red()*255);rgb[to+1]=(byte)Math.round(color.green()*255);rgb[to+2]=(byte)Math.round(color.blue()*255);
            }
            samples=rgb;format=RasterImage.Format.RGB8;
        }
        paintSamples(format,width,height,samples,placement,depth,interpolate);
    }
    void paintSamples(RasterImage.Format format,int width,int height,byte[] samples,
                              GraphicsModel.Matrix placement,int depth,boolean interpolate){
        if(format==RasterImage.Format.MASK8&&state.graphics.patternSpace()){
            var target=new ArrayList<GraphicsModel.Segment>();
            for(int y=0;y<height;y++)for(int x=0;x<width;){
                state.tick();if(samples[y*width+x]==0){x++;continue;}
                int start=x;while(x<width&&samples[y*width+x]!=0){state.tick();x++;}
                if(target.size()>Math.min(outer.limit,100000)-5)throw error("limitcheck: pattern mask geometry");
                target.add(new GraphicsModel.Move(placement.apply(start,y)));
                target.add(new GraphicsModel.Line(placement.apply(x,y)));
                target.add(new GraphicsModel.Line(placement.apply(x,y+1)));
                target.add(new GraphicsModel.Line(placement.apply(start,y+1)));
                target.add(new GraphicsModel.Close());
            }
            state.patterns.paintPattern(target,GraphicsModel.Paint.FILL,depth);
        }else state.graphics.image(RasterImage.takeOwnership(width,height,format,samples,placement,outer.maxImagePixels).withInterpolation(interpolate));
    }
    void readSamples(Object source,int depth,byte[] data){
        new ImageInput(source,depth,false).copy8(data);
    }
    private List<ImageInput> planes(List<?> sources,int depth){
        var planes=new ArrayList<ImageInput>(sources.size());
        ImageInput first=null;
        for(var source:sources){
            var input=new ImageInput(source,depth);
            if(explicit()&&source instanceof Procedure){
                if(first==null)first=input;
                else input.firstPlane=first;
            }
            planes.add(input);
        }
        return planes;
    }
    private final class ImageInput {
        private ImageInput firstPlane;
        private final Object source;
        private final int depth;
        private Object chunk;
        private int offset,length;
        private boolean used;
        private final boolean image;
        ImageInput(Object source,int depth){this(source,depth,explicit());}
        ImageInput(Object source,int depth,boolean image){this.source=source;this.depth=depth;this.image=image;}
        private ImageSamples.EndOfData exhausted(){
            if(!image)throw error("rangecheck");
            return new ImageSamples.EndOfData();
        }
        private void ensureChunk(){
            if(offset==length){
                Object value=source;
                if(source instanceof Procedure p){
                    if(state.noAccessObjects.contains(p))throw error("invalidaccess");
                    state.tick();state.runProcedure(p,depth+1);value=state.pop();
                }else if(used&&!image)throw error("rangecheck");
                used=true;
                state.readable(value);
                if(value instanceof String s)length=s.length();
                else if(value instanceof PsString s)length=s.length();
                else throw error("typecheck");
                if(firstPlane!=null&&length!=firstPlane.length)throw error("rangecheck: unequal procedure buffers");
                chunk=value;offset=0;
                if(length==0)throw exhausted();
            }
        }
        private boolean ended;
        int maskByte(boolean inverted){
            if(!ended){
                try{return next();}
                catch(ImageSamples.EndOfData end){ended=true;}
            }
            // Missing stencil bits must be transparent for either polarity.
            return inverted?0:255;
        }
        int next(){
            if(state.streams.isFile(source)){state.tick();int value=state.streams.readFile(source);if(value<0)throw exhausted();return value;}
            ensureChunk();state.tick();return chunk instanceof PsString s?s.get(offset++):((String)chunk).charAt(offset++)&255;
        }
        // Keep component procedures in row order. Consume only the
        // available chunk and charge the same two ticks per sample.
        void copyPlane(byte[] target,int at,int count,int stride){
            if(state.streams.isFile(source)){
                for(int i=0;i<count;i++,at+=stride){state.tick();target[at]=(byte)next();}
                return;
            }
            copyChunks(target,at,count,stride);
        }
        private void copyChunks(byte[] target,int at,int count,int stride){
            while(count>0){
                state.tick();ensureChunk();
                int n=Math.min(length-offset,count);
                long charge=2L*n-1;
                if(charge>state.remaining)throw error("execution limit");
                state.remaining-=(int)charge;
                if(chunk instanceof PsString s){
                    if(stride==1){
                        s.copyTo(offset,target,at,n);
                        at+=n;
                    }else for(int i=0;i<n;i++,at+=stride)target[at]=(byte)s.get(offset+i);
                }else{
                    String s=(String)chunk;
                    for(int i=0;i<n;i++,at+=stride)target[at]=(byte)s.charAt(offset+i);
                }
                offset+=n;count-=n;
            }
        }
        void copy8(byte[] target){
            if(source instanceof DecodeFilter filter&&!state.streams.buffered(filter)){
                if(state.streams.readDecoded(filter,target,0,target.length)!=target.length)throw error("rangecheck");
                return;
            }
            if(state.streams.isFile(source)){for(int i=0;i<target.length;i++)target[i]=(byte)next();return;}
            copyChunks(target,0,target.length,1);
        }
    }

    void execute(Opcode opcode,int depth){
        switch(opcode){
            case IMAGE -> {state.colors.checkColorChange();rasterImage(RasterImage.Format.GRAY8,depth);}
            case COLORIMAGE -> {state.colors.checkColorChange();colorImage(depth);}
            case IMAGEMASK -> rasterImage(RasterImage.Format.MASK8,depth);
            default -> throw new AssertionError(opcode);
        }
    }
}
