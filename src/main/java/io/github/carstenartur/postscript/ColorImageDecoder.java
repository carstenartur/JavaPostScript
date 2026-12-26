package io.github.carstenartur.postscript;

import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;

/** Packed ImageType 1, 3 and 4 rows with a host-supplied alternate-color conversion. */
record ColorImageDecoder(int limit,int maxImagePixels,int maxImageSamples,CmykColorTransform cmykTransform,Runnable tick) {
    RasterImage decode(int components,String alternate,ImageColorKey key,ExplicitImageMask alpha,int width,int height,int bits,
            GraphicsModel.Matrix m,GraphicsModel.Matrix ctm,List<IntSupplier> inputs,boolean multiple,
            double[] decode,UnaryOperator<double[]> convert,boolean interpolate){
        int perSource=multiple?1:components;
        if(bits!=1&&bits!=2&&bits!=4&&bits!=8&&bits!=12&&bits!=16)throw new IllegalArgumentException("rangecheck");
        boolean pixelMask=alpha!=null&&alpha.perPixel();
        int stride=perSource+(pixelMask?1:0);
        int channels=key==null&&alpha==null?3:4;
        long pixels=(long)width*height,row=(long)width*components;
        if(width==0||height==0||pixels>maxImagePixels||pixels>maxImageSamples/Math.max(channels,components)||
                row>limit||((long)width*stride*bits+7)/8*inputs.size()*height+(alpha==null?0:alpha.packedSize())>maxImageSamples)throw new IllegalArgumentException("limitcheck");
        double det=m.a()*m.d()-m.b()*m.c();if(det==0||!Double.isFinite(det))throw new IllegalArgumentException("undefinedresult");
        var placement=ctm.concat(new GraphicsModel.Matrix(m.d()/det,-m.b()/det,-m.c()/det,m.a()/det,
                (m.c()*m.f()-m.d()*m.e())/det,(m.b()*m.e()-m.a()*m.f())/det));

        var scan=new double[(int)row];var componentsAtPixel=new double[components];var rgb=new byte[(int)pixels*channels];
        byte[] rows=alpha!=null&&alpha.interleave()==2?new byte[Math.toIntExact(alpha.packedSize())]:null;
        int max=(1<<bits)-1;
        for(int y=0;y<height;y++){
            if(rows!=null)alpha.readRows(rows,y,height,inputs.getFirst(),tick);
            for(int channel=0;channel<inputs.size();channel++){
                int buffer=0,available=0;var in=inputs.get(channel);
                for(int slot=0,x=0;slot<width*stride;slot++){
                    tick.run();while(available<bits){buffer=(buffer<<8)|in.getAsInt();available+=8;}available-=bits;
                    int sample=(buffer>>>available)&max;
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
                    x++;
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
        if(alpha!=null&&(alpha.interpolate()||interpolate))
            return MaskResampler.render(alpha,rgb,width,height,placement,Math.min(maxImagePixels,maxImageSamples/4),tick,rows,interpolate);
        if(alpha!=null&&!pixelMask)
            return alpha.combine(rgb,width,height,placement,Math.min(maxImagePixels,maxImageSamples/4),tick,rows).withInterpolation(interpolate);
        return RasterImage.takeOwnership(width,height,channels==3?RasterImage.Format.RGB8:RasterImage.Format.RGBA8,rgb,placement,maxImagePixels).withInterpolation(interpolate);
    }
}
