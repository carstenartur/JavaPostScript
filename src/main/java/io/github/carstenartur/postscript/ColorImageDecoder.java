package io.github.carstenartur.postscript;

import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;

/**
 * Packed ImageType 1, 3 and 4 rows with a host-supplied alternate-color conversion.
 *
 * PLRM §§4.10.2, 4.10.4–4.10.6 distinguish source sample order, Decode mapping and masking. The
 * fast path must consume the same rows as the general path.
 */
record ColorImageDecoder(int limit,int maxImagePixels,int maxImageSamples,CmykColorTransform cmykTransform,Runnable tick) {
    RasterImage decode(int components,String alternate,ImageColorKey key,ExplicitImageMask alpha,int width,int height,int bits,
            GraphicsModel.Matrix m,GraphicsModel.Matrix ctm,List<IntSupplier> inputs,boolean multiple,
            double[] decode,UnaryOperator<double[]> convert,boolean interpolate){
        int perSource=multiple?1:components;
        ImageSamples.validate(bits);
        boolean pixelMask=alpha!=null&&alpha.perPixel();
        int stride=perSource+(pixelMask?1:0);
        int channels=key==null&&alpha==null?3:4;
        long pixels=(long)width*height,row=(long)width*components;
        if(width==0||height==0||pixels>maxImagePixels||pixels>maxImageSamples/Math.max(channels,components)||
                row>limit||((long)width*stride*bits+7)/8*inputs.size()*height+(alpha==null?0:alpha.packedSize())>maxImageSamples)throw new IllegalArgumentException("limitcheck");
        var placement=ctm.concat(m.inverse());
        var rgb=new byte[(int)pixels*channels];
        // Interleaved device CMYK can be converted without staging a full scanline.
        // Preserve row ordering for procedures and masks on the general path.
        if(!multiple&&key==null&&alpha==null&&convert==null&&"DeviceCMYK".equals(alternate)&&cmykTransform!=null){
            var input=new ImageSamples(inputs.getFirst(),bits);
            double[] ink=new double[4];
            int max=(1<<bits)-1;
            // A sampled grid is immutable. Arbitrary host callbacks must still see every pixel.
            // Cache the raw four-byte tuple only within this image and Decode array.
            long[] cache=bits==8&&pixels>=4096&&cmykTransform instanceof SampledCmykTransform?new long[4096]:null;
            int y=0;
            try{
                for(int at=0;y<height;y++){
                    input.beginRow();
                    for(int x=0;x<width;x++){
                        int tuple=0;
                        for(int j=0;j<4;j++){
                            tick.run();
                            int sample=input.next();
                            tuple=(tuple<<8)|sample;
                            double fraction=(double)sample/max;
                            ink[j]=Math.clamp((1-fraction)*decode[2*j]+fraction*decode[2*j+1],0,1);
                        }
                        tick.run();
                        int slot=(tuple*0x9e3779b9)>>>20;
                        if(cache!=null){
                            long hit=cache[slot];
                            if(hit!=0&&(int)(hit>>>32)==tuple){
                                rgb[at++]=(byte)(hit>>>16);
                                rgb[at++]=(byte)(hit>>>8);
                                rgb[at++]=(byte)hit;
                                continue;
                            }
                        }
                        var color=CmykColorTransform.convert(cmykTransform,ink[0],ink[1],ink[2],ink[3]);
                        rgb[at++]=(byte)Math.round(color.red()*255);
                        rgb[at++]=(byte)Math.round(color.green()*255);
                        rgb[at++]=(byte)Math.round(color.blue()*255);
                        if(cache!=null)cache[slot]=((long)tuple<<32)|0x01000000L
                                |((rgb[at-3]&255)<<16)|((rgb[at-2]&255)<<8)|(rgb[at-1]&255);
                    }
                }
            }catch(ImageSamples.EndOfData end){
                if(y==0)return null;
                height=y;
                rgb=java.util.Arrays.copyOf(rgb,y*width*3);
            }
            return RasterImage.takeOwnership(width,height,RasterImage.Format.RGB8,rgb,placement,maxImagePixels).withInterpolation(interpolate);
        }
        var scan=new double[(int)row];var componentsAtPixel=new double[components];
        byte[] rows=alpha!=null&&alpha.interleave()==2?new byte[Math.toIntExact(alpha.packedSize())]:null;
        var streams=new ImageSamples[inputs.size()];
        for(int i=0;i<streams.length;i++)streams[i]=new ImageSamples(inputs.get(i),bits);
        int max=(1<<bits)-1;
        int y=0;
        try{
            for(;y<height;y++){
                if(rows!=null)alpha.readRows(rows,y,height,inputs.getFirst(),tick);
                for(var stream:streams)stream.beginRow();
                for(int slot=0,x=0;slot<width*stride;slot++){
                    if(multiple&&bits==12)for(var plane:streams)plane.prefetch();
                    for(int channel=0;channel<inputs.size();channel++){
                        tick.run();int sample=streams[channel].next();
                        if(pixelMask&&slot%stride==0){
                            rgb[4*(y*width+slot/stride)+3]=alpha.opacity(sample);
                            continue;
                        }
                        double fraction=(double)sample/max;int component=multiple?channel:x%components;
                        if(key!=null&&!key.matches(component,sample)){
                            int pixel=y*width+(multiple?x:x/components);
                            rgb[pixel*4+3]=(byte)255;
                        }
                        scan[multiple?x*components+channel:x]=(1-fraction)*decode[2*component]+fraction*decode[2*component+1];
                        if(channel==inputs.size()-1)x++;
                    }
                }
                for(int x=0;x<width;x++){
                    tick.run();System.arraycopy(scan,x*components,componentsAtPixel,0,components);
                    double[] alt=convert==null?componentsAtPixel:convert.apply(componentsAtPixel);
                    if(convert==null)for(int j=0;j<components;j++)alt[j]=Math.clamp(alt[j],0,1);
                    GraphicsModel.Color color=switch(alternate){
                        case "DeviceGray"->new GraphicsModel.Color(alt[0],alt[0],alt[0]);
                        case "DeviceRGB"->new GraphicsModel.Color(alt[0],alt[1],alt[2]);
                        case "DeviceCMYK"->cmykTransform==null?GraphicsModel.Color.fromCmyk(alt[0],alt[1],alt[2],alt[3]):CmykColorTransform.convert(cmykTransform,alt[0],alt[1],alt[2],alt[3]);
                        default->throw new IllegalArgumentException("rangecheck");
                    };
                    int at=(y*width+x)*channels;rgb[at]=(byte)Math.round(color.red()*255);rgb[at+1]=(byte)Math.round(color.green()*255);rgb[at+2]=(byte)Math.round(color.blue()*255);
                }
            }
        }catch(ImageSamples.EndOfData end){
            if(y==0)return null;
        }
        if(alpha!=null&&!pixelMask){
            // Combine on the original common grid before dropping missing rows.
            int budget=Math.min(maxImagePixels,maxImageSamples/4);
            var result=alpha.interpolate()||interpolate
                    ?MaskResampler.render(alpha,rgb,width,height,placement,budget,tick,rows,interpolate)
                    :alpha.combine(rgb,width,height,placement,budget,tick,rows);
            return result.firstRows((int)((long)y*result.height()/height));
        }
        if(y<height){
            height=y;
            rgb=java.util.Arrays.copyOf(rgb,y*width*channels);
        }
        if(alpha!=null&&(alpha.interpolate()||interpolate))
            return MaskResampler.render(alpha,rgb,width,height,placement,Math.min(maxImagePixels,maxImageSamples/4),tick,rows,interpolate);
        return RasterImage.takeOwnership(width,height,channels==3?RasterImage.Format.RGB8:RasterImage.Format.RGBA8,rgb,placement,maxImagePixels).withInterpolation(interpolate);
    }
}
