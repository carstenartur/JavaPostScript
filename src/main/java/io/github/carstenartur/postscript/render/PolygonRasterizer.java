package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.*;
import java.awt.BasicStroke;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.image.SinglePixelPackedSampleModel;
import java.util.Arrays;

/** Bounded, four-by-four scan conversion for solid straight-edged marks.
 * Complete validation precedes any writes, so unsupported geometry can fall back. */
final class PolygonRasterizer {
    private static final int LIMIT=64;
    private final double[] x=new double[LIMIT],y=new double[LIMIT],cross=new double[LIMIT],point=new double[6];
    private final int[] direction=new int[LIMIT];
    private final int[] data;
    private final int width,height,offset,stride;
    private final double scale,tx,ty;
    private int[] coverage=new int[0];

    PolygonRasterizer(BufferedImage image,double scale,double left,double top){
        this.scale=scale;tx=-left*scale;ty=top*scale;
        width=image.getWidth();height=image.getHeight();
        var raster=image.getRaster();
        var buffer=(DataBufferInt)raster.getDataBuffer();
        var model=(SinglePixelPackedSampleModel)raster.getSampleModel();
        data=buffer.getData();
        stride=model.getScanlineStride();
        offset=buffer.getOffset()+model.getOffset(-raster.getSampleModelTranslateX(),-raster.getSampleModelTranslateY());
    }

    // Drop exact duplicates only. Treat the two signed zeros as one
    // coordinate without collapsing narrow but nonzero edges.
    private boolean sameVertex(int i,int j){
        return Double.compare(x[i]+0.0,x[j]+0.0)==0&&Double.compare(y[i]+0.0,y[j]+0.0)==0;
    }

    private int vertices(java.awt.Shape path,double dx,double dy){
        var it=path.getPathIterator(null);
        int n=0;
        while(!it.isDone()){
            int kind=it.currentSegment(point);
            it.next();
            if(kind==PathIterator.SEG_CLOSE){
                if(!it.isDone())return 0;
                break;
            }
            if(n==LIMIT||kind!=(n==0?PathIterator.SEG_MOVETO:PathIterator.SEG_LINETO))return 0;
            x[n]=point[0]*scale+tx+dx;y[n]=ty-point[1]*scale+dy;
            if(n==0||!sameVertex(n,n-1))n++;
        }
        if(n>1&&sameVertex(n-1,0))n--;
        return n;
    }

    boolean fill(Path2D.Double path,int rgb){
        int n=vertices(path,0,0);
        return n>=3&&paint(n,path.getWindingRule()==PathIterator.WIND_EVEN_ODD,rgb,false);
    }

    /** In small previews count touched subpixels, including shallow edges.
     * Only triangles and convex quads have a single guaranteed interval. */
    boolean sampled(java.awt.Shape path,double dx,double dy,int rgb){
        int n=vertices(path,dx,dy);
        if(n<3||n>4)return false;
        int sign=0;
        for(int i=0;i<n;i++){
            int j=(i+1)%n,k=(i+2)%n;
            double turn=(x[j]-x[i])*(y[k]-y[j])-(y[j]-y[i])*(x[k]-x[j]);
            if(turn==0)continue;
            int side=turn>0?1:-1;
            if(sign!=0&&sign!=side)return false;
            sign=side;
        }
        return sign!=0&&paint(n,false,rgb,true);
    }

    boolean line(Drawing d,BasicStroke stroke,int rgb){
        var m=d.strokeMatrix();
        if(d.path().size()!=2||!d.dash().isEmpty()||d.lineCap()==BasicStroke.CAP_ROUND
                ||m.b()!=0||m.c()!=0||Double.compare(Math.abs(m.a()),Math.abs(m.d()))!=0
                ||!(d.path().get(0) instanceof Move a)||!(d.path().get(1) instanceof Line b))return false;
        double ax=a.point().x()*scale+tx,ay=ty-a.point().y()*scale;
        double bx=b.point().x()*scale+tx,by=ty-b.point().y()*scale;
        double dx=bx-ax,dy=by-ay,length=Math.hypot(dx,dy);
        if(!(length>0))return false;
        double half=Math.max(0.25,stroke.getLineWidth()*Math.abs(m.a())*scale)*0.5;
        double u=dx/length*half,v=dy/length*half;
        if(d.lineCap()==BasicStroke.CAP_SQUARE){ax-=u;ay-=v;bx+=u;by+=v;}
        x[0]=ax-v;y[0]=ay+u;x[1]=bx-v;y[1]=by+u;
        x[2]=bx+v;y[2]=by-u;x[3]=ax+v;y[3]=ay-u;
        return paint(4,false,rgb,false);
    }

    private boolean paint(int n,boolean evenOdd,int rgb,boolean sampled){
        double low=Double.POSITIVE_INFINITY,high=Double.NEGATIVE_INFINITY;
        for(int i=0;i<n;i++){
            if(!(Math.abs(x[i])<1e7&&Math.abs(y[i])<1e7))return false;
            low=Math.min(low,y[i]);high=Math.max(high,y[i]);
        }
        // A very thin filled mark can fall between all four sample centres.
        if(!sampled&&high-low<.25)return false;
        int first=Math.max(0,(int)Math.floor(low)),end=Math.min(height,(int)Math.ceil(high));
        if(first>=end)return true;
        if(width>65536||(long)n*n*(end-first)>32_000_000L)return false;
        if(coverage.length==0)coverage=new int[width];
        for(int row=first;row<end;row++){
            int left=width,right=0;
            for(int sub=0;sub<4;sub++){
                int count=sampled?band(n,row+sub*.25):intersections(n,row+(sub+.5)*.25);
                int winding=0,start=0,last=0;
                for(int k=0;k<count;k++){
                    int before=winding;
                    winding=(sampled||evenOdd)?winding^1:winding+direction[k];
                    if(before==0)start=k;
                    if(winding!=0||cross[k]<=cross[start])continue;
                    int a=Math.max(last,(int)Math.floor(cross[start]*4));
                    int b=Math.min(width*4,(int)Math.ceil(cross[k]*4));
                    if(a>=b)continue;
                    last=b;
                    left=Math.min(left,a>>2);right=Math.max(right,(b+3)>>2);
                    int firstPixel=a>>2,lastPixel=(b-1)>>2;
                    if(firstPixel==lastPixel)coverage[firstPixel]+=b-a;
                    else{
                        coverage[firstPixel]+=4-(a&3);
                        for(int i=firstPixel+1;i<lastPixel;i++)coverage[i]+=4;
                        coverage[lastPixel]+=1+((b-1)&3);
                    }
                }
            }
            int base=offset+row*stride;
            for(int i=left;i<right;i++){
                int hits=coverage[i];
                if(hits==0)continue;
                coverage[i]=0;
                if(hits==16){
                    int j=i+1;
                    while(j<right&&coverage[j]==16)j++;
                    Arrays.fill(data,base+i,base+j,rgb);
                    Arrays.fill(coverage,i,j,0);
                    i=j-1;
                }else data[base+i]=over(data[base+i],rgb,sampled?Java2DRenderer.opacity(hits):(hits*255+8)/16);
            }
        }
        return true;
    }

    // Project the part of each edge inside a quarter-pixel band onto x.
    private int band(int n,double top){
        double low=Double.POSITIVE_INFINITY,high=Double.NEGATIVE_INFINITY;
        for(int i=0,j=n-1;i<n;j=i++){
            int a=y[i]<y[j]?i:j,b=a==i?j:i;
            if(y[b]<=top||y[a]>=top+.25||y[b]<=y[a])continue;
            double slope=(x[b]-x[a])/(y[b]-y[a]);
            double u=y[a]>=top?x[a]:x[a]+slope*(top-y[a]);
            double v=y[b]<=top+.25?x[b]:x[a]+slope*(top+.25-y[a]);
            low=Math.min(low,Math.min(u,v));high=Math.max(high,Math.max(u,v));
        }
        if(!(low<high))return 0;
        cross[0]=low;cross[1]=high;
        return 2;
    }

    // Half-open edges count shared vertices exactly once. Sort crossings
    // together with their direction for nonzero winding and self-intersections.
    private int intersections(int n,double sample){
        int count=0;
        for(int i=0,j=n-1;i<n;j=i++){
            if((y[j]>sample)==(y[i]>sample))continue;
            double at=x[j]+(sample-y[j])*(x[i]-x[j])/(y[i]-y[j]);
            int k=count++;
            while(k>0&&cross[k-1]>at){
                cross[k]=cross[k-1];direction[k]=direction[k-1];k--;
            }
            cross[k]=at;direction[k]=y[i]>y[j]?1:-1;
        }
        return count;
    }

    private static int over(int dst,int src,int alpha){
        int old=dst>>>24;
        if(old==0)return alpha<<24|(src&0xffffff);
        int back=old*(255-alpha),front=alpha*255,total=back+front;
        int result=((total+127)/255)<<24;
        for(int shift=0;shift<=16;shift+=8){
            int sum=((src>>>shift)&255)*front+((dst>>>shift)&255)*back;
            result|=((sum+total/2)/total)<<shift;
        }
        return result;
    }
}
