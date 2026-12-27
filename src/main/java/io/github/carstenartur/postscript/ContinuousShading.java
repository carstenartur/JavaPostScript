package io.github.carstenartur.postscript;

import java.util.List;
import io.github.carstenartur.postscript.GraphicsModel.*;

/** Analytic function-based, axial and radial shading, independent of the output renderer. */
public record ContinuousShading(int type, String colorSpace, List<Double> coords,
        List<Double> domain, boolean extendStart, boolean extendEnd, Function function, Matrix matrix,CmykColorTransform transform) implements Shading {
    public ContinuousShading(int type,String colorSpace,List<Double> coords,List<Double> domain,boolean extendStart,boolean extendEnd,Function function,Matrix matrix){this(type,colorSpace,coords,domain,extendStart,extendEnd,function,matrix,null);}
    public ContinuousShading {
        coords=List.copyOf(coords);domain=List.copyOf(domain);
    }
    public sealed interface Function permits Exponential, Stitching, Sampled, SampledGrid, Channels, CalculatorFunction {
        List<Double> domain();
        List<Double> range();
        double component(double input,int channel);
        default int estimate(){return 1;}
        default double component(double x,double y,int channel){throw new IllegalArgumentException("rangecheck: function dimensions");}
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
        @Override public int estimate(){int max=0;for(var f:functions)max=Math.max(max,f.estimate());return max+functions.size();}
        public double component(double input,int channel){
            double t=Math.clamp(input,domain.get(0),domain.get(1));int i=0;
            while(i<bounds.size()&&t>=bounds.get(i))i++;
            double a=i==0?domain.get(0):bounds.get(i-1),b=i==bounds.size()?domain.get(1):bounds.get(i);
            double f=PsNumbers.equal(a,b)?0:(t-a)/(b-a);
            return bounded(functions.get(i).component(encode.get(2*i)+f*(encode.get(2*i+1)-encode.get(2*i)),channel),channel);
        }
    }
    static boolean samplePrecision(int bits){
        return switch(bits){case 1,2,4,8,12,16,24,32 -> true;default -> false;};
    }
    private static byte[] checkedSamples(byte[] data,int bits,long points,List<Double> range,List<Double> decode){
        if(!samplePrecision(bits)||range.isEmpty()||range.size()%2!=0||decode.size()!=range.size())
            throw new IllegalArgumentException("rangecheck: sampled function channels or precision");
        // Divide the available bits first so even very large grids cannot overflow.
        if(points>(8L*data.length)/bits/(range.size()/2))
            throw new IllegalArgumentException("rangecheck: truncated samples");
        return data.clone();
    }
    private static double normalizedSample(byte[] data,long index,int bits){
        long offset=index*bits;
        if(bits==8)return (data[(int)index]&255)/255.0;
        long value=0;
        for(int i=0;i<bits;i++){
            long at=offset+i;
            value=(value<<1)|((data[(int)(at>>>3)]>>>(7-(int)(at&7)))&1);
        }
        return value/(double)((1L<<bits)-1);
    }
    /** One-dimensional, linearly interpolated sampled function. */
    public record Sampled(List<Double> domain,List<Double> range,int size,int bits,List<Double> encode,List<Double> decode,byte[] data) implements Function {
        public Sampled {
            domain=List.copyOf(domain);
            encode=List.copyOf(encode);
            if(size<=0||domain.size()!=2||encode.size()!=2)
                throw new IllegalArgumentException("rangecheck: sampled function dimensions");
            range=List.copyOf(range);
            decode=List.copyOf(decode);
            data=checkedSamples(data,bits,size,range,decode);
        }
        @Override public byte[] data(){return data.clone();}
        private double sample(int index,int channel){
            int channels=range.size()/2;
            return normalizedSample(data,(long)index*channels+channel,bits);
        }
        public double component(double input,int channel){
            double t=(Math.clamp(input,domain.get(0),domain.get(1))-domain.get(0))/(domain.get(1)-domain.get(0));
            double e=Math.clamp(encode.get(0)+t*(encode.get(1)-encode.get(0)),0,size-1);
            int i=(int)Math.floor(e),j=Math.min(i+1,size-1);double f=e-i;
            double v=sample(i,channel)*(1-f)+sample(j,channel)*f;
            return bounded(decode.get(2*channel)+v*(decode.get(2*channel+1)-decode.get(2*channel)),channel);
        }
    }
    /** Parallel scalar functions, each producing one color component. */
    public record Channels(List<Double> domain,List<Function> functions) implements Function {
        public Channels {domain=List.copyOf(domain);functions=List.copyOf(functions);}
        public List<Double> range(){return List.of();}
        @Override public int estimate(){int max=1;for(var f:functions)max=Math.max(max,f.estimate());return max;}
        public double component(double input,int channel){return functions.get(channel).component(input,0);}
        public double component(double x,double y,int channel){return functions.get(channel).component(x,y,0);}
    }
    /** Two-dimensional, bilinearly interpolated sampled function. First input varies fastest. */
    public record SampledGrid(List<Double> domain,List<Double> range,int width,int height,int bits,List<Double> encode,List<Double> decode,byte[] data) implements Function {
        public SampledGrid {
            domain=List.copyOf(domain);
            encode=List.copyOf(encode);
            if(width<=0||height<=0||domain.size()!=4||encode.size()!=4)
                throw new IllegalArgumentException("rangecheck: sampled function dimensions");
            range=List.copyOf(range);
            decode=List.copyOf(decode);
            data=checkedSamples(data,bits,(long)width*height,range,decode);
        }
        @Override public byte[] data(){return data.clone();}
        private double sample(int x,int y,int channel){
            int channels=range.size()/2;
            return normalizedSample(data,((long)y*width+x)*channels+channel,bits);
        }
        public double component(double input,int channel){throw new IllegalArgumentException("rangecheck: two-dimensional function");}
        private double encoded(double x,int axis,int size){
            int i=2*axis;
            double t=(Math.clamp(x,domain.get(i),domain.get(i+1))-domain.get(i))/(domain.get(i+1)-domain.get(i));
            return Math.clamp(encode.get(i)+t*(encode.get(i+1)-encode.get(i)),0,size-1);
        }
        public double component(double x,double y,int channel){
            double u=encoded(x,0,width),v=encoded(y,1,height);int a=(int)u,b=(int)v,c=Math.min(a+1,width-1),d=Math.min(b+1,height-1);
            double f=u-a,g=v-b,z=(sample(a,b,channel)*(1-f)+sample(c,b,channel)*f)*(1-g)+(sample(a,d,channel)*(1-f)+sample(c,d,channel)*f)*g;
            return bounded(decode.get(2*channel)+z*(decode.get(2*channel+1)-decode.get(2*channel)),channel);
        }
    }
    /** Parameter of the last valid circle covering the location (PostScript painting order). */
    double parameter(double x,double y){
        return new Geometry().parameter(x,y);
    }

    // One projection or quadratic per shading. Preserve evaluation order
    // at tangencies, including the stable root and the radius constraint.
    private final class Geometry {
        private final boolean axial=type==2;
        private final double x0=coords.get(0),y0=coords.get(1);
        private final double dx=coords.get(axial?2:3)-x0,dy=coords.get(axial?3:4)-y0;
        private final double r=axial?0:coords.get(2),dr=axial?0:coords.get(5)-r;
        private final double a=dx*dx+dy*dy-dr*dr;
        private boolean valid(double t){
            return Double.isFinite(t)&&(t>=0||extendStart)&&(t<=1||extendEnd)&&(axial||r+t*dr>=0);
        }
        double parameter(double x,double y){
            x-=x0;y-=y0;
            if(axial){
                double t=(x*dx+y*dy)/a;
                return valid(t)?t:Double.NaN;
            }
            double b=-2*(x*dx+y*dy+r*dr),c=x*x+y*y-r*r;
            if(a==0){
                double t=b==0?Double.NaN:-c/b;return valid(t)?t:Double.NaN;
            }
            double disc=b*b-4*a*c;
            if(disc<0)return Double.NaN;
            double q=-0.5*(b+Math.copySign(Math.sqrt(disc),b));
            double t0=q/a,t1=q==0?-b/(2*a):c/q;
            boolean first=valid(t0),second=valid(t1);
            if(first&&second)return Math.max(t0,t1);
            return first?t0:second?t1:Double.NaN;
        }
    }
    public RasterImage raster(double x,double y,double width,double height,int columns,int rows,long maxPixels){
        return rasterWindow(x,y,width,height,columns,rows,maxPixels,0,0,columns,rows);
    }

    /** Evaluate a half-open pixel window on the original sampling grid. The
     * transparent exterior must be clipped by the caller. Charge full work
     * and retain full evaluation for calculators and host color transforms. */
    public RasterImage rasterWindow(double x,double y,double width,double height,int columns,int rows,long maxPixels,
                                    int left,int top,int right,int bottom){
        RasterImage.checkRasterSize(columns,rows,maxPixels,"shading");
        java.util.Objects.checkFromToIndex(left,right,columns);
        java.util.Objects.checkFromToIndex(top,bottom,rows);
        if((left!=0||top!=0||right!=columns||bottom!=rows)
                &&(transform!=null&&!(transform instanceof SampledCmykTransform)||!canSkip(function))){
            left=top=0;right=columns;bottom=rows;
        }
        if((long)columns*rows*Shading.channels(colorSpace)*function.estimate()>256_000_000L)throw new IllegalArgumentException("limitcheck: shading function work");
        double det=matrix.a()*matrix.d()-matrix.b()*matrix.c();
        var inverse=new Matrix(matrix.d()/det,-matrix.b()/det,-matrix.c()/det,matrix.a()/det,
            (matrix.c()*matrix.f()-matrix.d()*matrix.e())/det,(matrix.b()*matrix.e()-matrix.a()*matrix.f())/det);
        byte[] rgba=new byte[columns*rows*4];double[] values=new double[Shading.channels(colorSpace)];
        double sx=width/columns,sy=height/rows;
        // Extended gradients often repeat the same endpoint across most of a row.
        // Never elide calls to a host-supplied color transform.
        boolean reuse=type!=1&&(transform==null||transform instanceof SampledCmykTransform);
        var geometry=type==1||top==bottom||left==right?null:new Geometry();
        double previous=Double.NaN;
        int source=-1;
        for(int j=top;j<bottom;j++)for(int i=left;i<right;i++){
            Point p=inverse.apply(x+(i+.5)*sx,y+height-(j+.5)*sy);
            double v=0;
            if(type==1){
                if(p.x()<domain.get(0)||p.x()>domain.get(1)||p.y()<domain.get(2)||p.y()>domain.get(3))continue;
            }else{
                double t=geometry.parameter(p.x(),p.y());if(!Double.isFinite(t))continue;
                v=domain.get(0)+Math.clamp(t,0,1)*(domain.get(1)-domain.get(0));
            }
            int at=(j*columns+i)*4;
            if(reuse){
                if(source>=0&&Double.compare(previous,v)==0){
                    System.arraycopy(rgba,source,rgba,at,4);
                    continue;
                }
                previous=v;
                source=at;
            }
            for(int k=0;k<values.length;k++)values[k]=Math.clamp(type==1?function.component(p.x(),p.y(),k):function.component(v,k),0,1);
            Shading.color(rgba,at,colorSpace,transform,values);
        }
        return RasterImage.takeOwnership(columns,rows,RasterImage.Format.RGBA8,rgba,new Matrix(sx,0,0,-sy,x,y+height),maxPixels);
    }
    private static boolean canSkip(Function f){
        if(f instanceof Channels channels){
            for(var component:channels.functions())if(!canSkip(component))return false;
            return true;
        }
        return f instanceof Sampled||f instanceof SampledGrid;
    }
}
