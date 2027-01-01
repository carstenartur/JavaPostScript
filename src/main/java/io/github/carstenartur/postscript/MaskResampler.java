package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsModel.Matrix;

/**
 * Independent pixel-center sampling of ImageType 3 color and coverage.
 *
 * PLRM §4.10.6, Tables 4.23–4.24 give data and mask their own Interpolate settings. Grid size and
 * the interpolation kernel are implementation choices.
 */
final class MaskResampler {
    private MaskResampler(){}
    private static int axis(int source,int mask,double span,boolean smoothColor,boolean smoothMask){
        int minimum=Math.max(source,mask);
        // Keep edges of the unsmoothed plane on sample boundaries.
        int multiple=smoothColor?(smoothMask?1:mask):source;
        double requested=Math.max(minimum,Math.ceil(span));
        if(!Double.isFinite(requested)||requested>Integer.MAX_VALUE)throw new IllegalArgumentException("limitcheck: mask axis");
        double rounded=Math.ceil(requested/multiple)*multiple;
        if(rounded>Integer.MAX_VALUE)throw new IllegalArgumentException("limitcheck: mask axis");
        return (int)rounded;
    }
    private record Plane(byte[] bytes,int width,int height,int stride,int offset,boolean smooth){
        int sample(int x,int y,int channel){
            return bytes[(y*width+x)*stride+offset+channel]&255;
        }
        byte at(double u,double v,int channel){
            if(!smooth)return (byte)sample((int)(u*width),(int)(v*height),channel);
            double x=Math.clamp(u*width-.5,0,width-1),y=Math.clamp(v*height-.5,0,height-1);
            int x0=(int)x,y0=(int)y,x1=Math.min(x0+1,width-1),y1=Math.min(y0+1,height-1);
            double fx=x-x0,fy=y-y0;
            double top=(1-fx)*sample(x0,y0,channel)+fx*sample(x1,y0,channel);
            double bottom=(1-fx)*sample(x0,y1,channel)+fx*sample(x1,y1,channel);
            return (byte)Math.round((1-fy)*top+fy*bottom);
        }
    }
    static RasterImage render(ExplicitImageMask mask,byte[] rgba,int w,int h,Matrix placement,
                              int limit,Runnable tick,byte[] packed,boolean smoothColor){
        int cols=axis(w,mask.width(),w*Math.hypot(placement.a(),placement.b()),smoothColor,mask.interpolate());
        int rows=axis(h,mask.height(),h*Math.hypot(placement.c(),placement.d()),smoothColor,mask.interpolate());
        long size=(long)cols*rows;
        if(size>limit||size>Integer.MAX_VALUE/4)throw new IllegalArgumentException("limitcheck: interpolated mask");
        var color=new Plane(rgba,w,h,4,0,smoothColor);
        Plane alpha;
        if(mask.perPixel())alpha=new Plane(rgba,w,h,4,3,mask.interpolate());
        else{
            var coverage=new byte[mask.width()*mask.height()];
            for(int y=0;y<mask.height();y++){
                int bits=0;
                for(int x=0;x<mask.width();x++){
                    if((x&7)==0){tick.run();bits=mask.readByte(packed,x,y);}
                    coverage[y*mask.width()+x]=mask.opacity(bits&(128>>(x&7)));
                }
            }
            alpha=new Plane(coverage,mask.width(),mask.height(),1,0,mask.interpolate());
        }
        var result=new byte[4*(int)size];
        for(int y=0;y<rows;y++)for(int x=0;x<cols;x++){
            tick.run();
            double u=(x+.5)/cols,v=(y+.5)/rows;
            int at=4*(y*cols+x);
            for(int c=0;c<3;c++)result[at+c]=color.at(u,v,c);
            result[at+3]=alpha.at(u,v,0);
        }
        var transform=placement.concat(new Matrix((double)w/cols,0,0,(double)h/rows,0,0));
        return RasterImage.takeOwnership(cols,rows,RasterImage.Format.RGBA8,result,transform,limit)
                .withInterpolation(smoothColor&&mask.interpolate());
    }
}
