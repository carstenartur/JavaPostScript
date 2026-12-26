package io.github.carstenartur.postscript;

import java.util.List;
import io.github.carstenartur.postscript.GraphicsModel.*;

/** Analytic axial/radial shading, independent of the output renderer. */
public record ContinuousShading(int type, String colorSpace, List<Double> coords,
        List<Double> domain, boolean extendStart, boolean extendEnd, Function function, Matrix matrix) {
    public ContinuousShading {
        coords=List.copyOf(coords);domain=List.copyOf(domain);
    }
    public sealed interface Function permits Exponential, Stitching, Sampled {
        List<Double> domain();
        List<Double> range();
        double component(double input,int channel);
        default double bounded(double value,int channel){
            return range().isEmpty()?value:Math.clamp(value,range().get(2*channel),range().get(2*channel+1));
        }
    }
    public record Exponential(List<Double> domain,List<Double> range,List<Double> c0,List<Double> c1,double exponent) implements Function {
        public Exponential {domain=List.copyOf(domain);range=List.copyOf(range);c0=List.copyOf(c0);c1=List.copyOf(c1);}
        public double component(double input,int channel){
            double t=Math.pow(Math.clamp(input,domain.get(0),domain.get(1)),exponent);
            return bounded(c0.get(channel)+t*(c1.get(channel)-c0.get(channel)),channel);
        }
    }
    public record Stitching(List<Double> domain,List<Double> range,List<Function> functions,List<Double> bounds,List<Double> encode) implements Function {
        public Stitching {domain=List.copyOf(domain);range=List.copyOf(range);functions=List.copyOf(functions);bounds=List.copyOf(bounds);encode=List.copyOf(encode);}
        public double component(double input,int channel){
            double t=Math.clamp(input,domain.get(0),domain.get(1));int i=0;
            while(i<bounds.size()&&t>=bounds.get(i))i++;
            double a=i==0?domain.get(0):bounds.get(i-1),b=i==bounds.size()?domain.get(1):bounds.get(i);
            double f=a==b?0:(t-a)/(b-a);
            return bounded(functions.get(i).component(encode.get(2*i)+f*(encode.get(2*i+1)-encode.get(2*i)),channel),channel);
        }
    }
    /** One-dimensional, linearly interpolated sampled function. */
    public record Sampled(List<Double> domain,List<Double> range,int size,int bits,List<Double> encode,List<Double> decode,byte[] data) implements Function {
        public Sampled {domain=List.copyOf(domain);range=List.copyOf(range);encode=List.copyOf(encode);decode=List.copyOf(decode);data=data.clone();}
        @Override public byte[] data(){return data.clone();}
        private double sample(int index,int channel){
            int channels=range.size()/2;
            long offset=((long)index*channels+channel)*bits,value=0;
            for(int i=0;i<bits;i++){long at=offset+i;value=(value<<1)|((data[(int)(at>>>3)]>>>(7-(int)(at&7)))&1);}
            return value/(double)((1L<<bits)-1);
        }
        public double component(double input,int channel){
            double t=(Math.clamp(input,domain.get(0),domain.get(1))-domain.get(0))/(domain.get(1)-domain.get(0));
            double e=Math.clamp(encode.get(0)+t*(encode.get(1)-encode.get(0)),0,size-1);
            int i=(int)Math.floor(e),j=Math.min(i+1,size-1);double f=e-i;
            double v=sample(i,channel)*(1-f)+sample(j,channel)*f;
            return bounded(decode.get(2*channel)+v*(decode.get(2*channel+1)-decode.get(2*channel)),channel);
        }
    }
    private double coordinate(int i){return coords.get(i);}
    private boolean valid(double t){
        return Double.isFinite(t)&&(t>=0||extendStart)&&(t<=1||extendEnd)&&(type!=3||coordinate(2)+t*(coordinate(5)-coordinate(2))>=0);
    }
    /** Parameter of the last valid circle covering the location (PostScript painting order). */
    double parameter(double x,double y){
        x-=coordinate(0);y-=coordinate(1);
        if(type==2){
            double dx=coordinate(2)-coordinate(0),dy=coordinate(3)-coordinate(1);
            double t=(x*dx+y*dy)/(dx*dx+dy*dy);
            return valid(t)?t:Double.NaN;
        }
        double dx=coordinate(3)-coordinate(0),dy=coordinate(4)-coordinate(1),r=coordinate(2),dr=coordinate(5)-r;
        double a=dx*dx+dy*dy-dr*dr,b=-2*(x*dx+y*dy+r*dr),c=x*x+y*y-r*r;
        if(a==0){
            double t=b==0?Double.NaN:-c/b;return valid(t)?t:Double.NaN;
        }
        double disc=b*b-4*a*c;
        if(disc<0)return Double.NaN;
        double q=-0.5*(b+Math.copySign(Math.sqrt(disc),b));
        double t0=q/a,t1=q==0?-b/(2*a):c/q;
        if(valid(t0)&&valid(t1))return Math.max(t0,t1);
        return valid(t0)?t0:valid(t1)?t1:Double.NaN;
    }
    public RasterImage raster(double x,double y,double width,double height,int columns,int rows,long maxPixels){
        if(columns<=0||rows<=0||(long)columns*rows>Math.min(maxPixels,Integer.MAX_VALUE/4))throw new IllegalArgumentException("limitcheck: shading raster");
        double det=matrix.a()*matrix.d()-matrix.b()*matrix.c();
        var inverse=new Matrix(matrix.d()/det,-matrix.b()/det,-matrix.c()/det,matrix.a()/det,
            (matrix.c()*matrix.f()-matrix.d()*matrix.e())/det,(matrix.b()*matrix.e()-matrix.a()*matrix.f())/det);
        byte[] rgba=new byte[columns*rows*4];
        double sx=width/columns,sy=height/rows;
        for(int j=0;j<rows;j++)for(int i=0;i<columns;i++){
            Point p=inverse.apply(x+(i+.5)*sx,y+height-(j+.5)*sy);
            double t=parameter(p.x(),p.y());if(!Double.isFinite(t))continue;
            double v=domain.get(0)+Math.clamp(t,0,1)*(domain.get(1)-domain.get(0));
            int at=(j*columns+i)*4;
            if(colorSpace.equals("DeviceGray"))rgba[at]=rgba[at+1]=rgba[at+2]=sample(function.component(v,0));
            else for(int k=0;k<3;k++)rgba[at+k]=sample(function.component(v,k));
            rgba[at+3]=(byte)255;
        }
        return RasterImage.takeOwnership(columns,rows,RasterImage.Format.RGBA8,rgba,new Matrix(sx,0,0,-sy,x,y+height),maxPixels);
    }
    private static byte sample(double v){return (byte)Math.round(Math.clamp(v,0,1)*255);}
}
