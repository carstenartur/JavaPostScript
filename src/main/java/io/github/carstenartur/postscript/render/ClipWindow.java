package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.*;

// PLRM §7.5.1 defines pixel coverage. Centre sampling is retained for legacy jobs.
/** Binary device clip. Explicit profiles cover each intersected pixel.
 * Compatibility contours sample row centres. Validate the whole chain before writing. */
final class ClipWindow extends io.github.carstenartur.document.desktop.PolygonRasterizer.Window {
    private static final int DEPTH=8;
    private final double[] x=new double[4*DEPTH],y=new double[4*DEPTH];
    private final int[] count=new int[DEPTH];
    private int depth,min,max;

    @Override public void reset(int width,int height){
        depth=0;
        min=top=0;
        max=width;
        bottom=height;
    }

    boolean set(Clip clip,int width,int height,double scale,double tx,double ty){
        reset(width,height);
        int levels=0;
        for(var c=clip;c!=null;c=c.parent()){
            if(++levels>DEPTH||c.stencilTile()||!intersect(c,scale,tx,ty))return false;
        }
        return true;
    }

    /** Reuse the direct writer's rectangular windows for Java2D images and vectors. */
    boolean installRectangles(java.awt.Graphics2D graphics,Clip clip,int width,int height){
        var m=graphics.getTransform();
        if(!set(clip,width,height,m.getScaleX(),m.getTranslateX(),m.getTranslateY())||depth!=0)return false;
        graphics.setTransform(new java.awt.geom.AffineTransform());
        try{graphics.clipRect(min,top,Math.max(0,max-min),Math.max(0,bottom-top));}
        finally{graphics.setTransform(m);}
        return true;
    }

    private static int pixel(double edge){
        return (int)Math.ceil(edge-.5);
    }

    private boolean intersect(Clip c,double scale,double tx,double ty){
        var path=c.path();
        if(path.size()>8)return false;
        int start=depth*4,n=0;
        for(int i=0;i<path.size();i++){
            Segment segment=path.get(i);
            Point p;
            if(i==0&&segment instanceof Move m)p=m.point();
            else if(i>0&&segment instanceof Line l)p=l.point();
            else if(i==path.size()-1&&segment instanceof Close)break;
            else return false;
            double u=p.x()*scale+tx,v=ty-p.y()*scale;
            if(!(Math.abs(u)<1e7&&Math.abs(v)<1e7))return false;
            if(n>0&&same(start+n-1,u,v))continue;
            if(n>=3&&same(start,u,v)){
                if(i+1==path.size()||i+2==path.size()&&path.getLast() instanceof Close)break;
                return false;
            }
            if(n==4)return false;
            x[start+n]=u;y[start+n]=v;n++;
        }
        if(n<3)return false;
        double lo=x[start],hi=lo,a=y[start],b=a;
        int sign=0;
        boolean rectangle=n==4;
        for(int k=0;k<n;k++){
            int i=start+k,j=start+(k+1)%n,l=start+(k+2)%n;
            double dx=x[j]-x[i],dy=y[j]-y[i];
            if(dx!=0&&dy!=0)rectangle=false;
            double cross=dx*(y[l]-y[j])-dy*(x[l]-x[j]);
            int turn=cross>0?1:-1;
            if(cross==0||sign!=0&&sign!=turn)return false;
            sign=turn;
            lo=Math.min(lo,x[i]);hi=Math.max(hi,x[i]);
            a=Math.min(a,y[i]);b=Math.max(b,y[i]);
        }
        if(c.pixelCoverage()){
            // A covered rectangle has the same span on every touched row.
            // Nonrectangular coverage is handled by the device clip adapter.
            if(!rectangle)return false;
            top=Math.max(top,(int)Math.floor(a));bottom=Math.min(bottom,(int)Math.ceil(b));
            min=Math.max(min,(int)Math.floor(lo));max=Math.min(max,(int)Math.ceil(hi));
            return true;
        }
        top=Math.max(top,pixel(a));bottom=Math.min(bottom,pixel(b));
        min=Math.max(min,pixel(lo));max=Math.min(max,pixel(hi));
        if(!rectangle)count[depth++]=n;
        return true;
    }

    private boolean same(int i,double u,double v){
        return Double.compare(x[i]+0.0,u+0.0)==0&&Double.compare(y[i]+0.0,v+0.0)==0;
    }

    @Override public boolean row(int row){
        left=min;right=max;
        double at=row+.5;
        for(int k=0;k<depth;k++){
            int start=4*k,end=start+count[k];
            double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
            for(int i=start,j=end-1;i<end;j=i++){
                if((y[j]>at)==(y[i]>at))continue;
                double u=x[j]+(at-y[j])*(x[i]-x[j])/(y[i]-y[j]);
                lo=Math.min(lo,u);hi=Math.max(hi,u);
            }
            left=Math.max(left,pixel(lo));right=Math.min(right,pixel(hi));
        }
        return left<right;
    }
}
