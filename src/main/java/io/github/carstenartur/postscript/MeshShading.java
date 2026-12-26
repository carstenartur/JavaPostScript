package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/** Gouraud triangle mesh. Optional scalar functions are evaluated after interpolation. */
public record MeshShading(String colorSpace,List<Triangle> triangles,ContinuousShading.Function function,Matrix matrix,CmykColorTransform transform) implements Shading {
    public record Vertex(double x,double y,List<Double> values){
        public Vertex {values=List.copyOf(values);}
    }
    public record Triangle(Vertex a,Vertex b,Vertex c){}
    public MeshShading(String colorSpace,List<Triangle> triangles,ContinuousShading.Function function,Matrix matrix){this(colorSpace,triangles,function,matrix,null);}
    public MeshShading {triangles=List.copyOf(triangles);}
    public int channels(){return function!=null?1:Shading.channels(colorSpace);}
    public List<Double> decode(){
        double minX=Double.POSITIVE_INFINITY,maxX=Double.NEGATIVE_INFINITY,minY=minX,maxY=maxX,min=inputMinimum(),max=inputMaximum();
        for(var t:triangles)for(var v:List.of(t.a,t.b,t.c)){
            minX=Math.min(minX,v.x);maxX=Math.max(maxX,v.x);minY=Math.min(minY,v.y);maxY=Math.max(maxY,v.y);
            if(function!=null){min=Math.min(min,v.values.getFirst());max=Math.max(max,v.values.getFirst());}
        }
        if(triangles.isEmpty())return List.of(0d,1d,0d,1d,min,max);
        var result=new ArrayList<>(List.of(minX,upper(minX,maxX),minY,upper(minY,maxY)));
        for(int i=0;i<channels();i++){result.add(min);result.add(upper(min,max));}
        return List.copyOf(result);
    }
    private static double upper(double low,double high){
        double value=low==high?Math.nextUp(low):high;
        if(!Double.isFinite(value-low)||value<=low)throw new IllegalArgumentException("rangecheck: mesh decode interval");
        return value;
    }
    private double inputMinimum(){return function==null?0:function.domain().getFirst();}
    private double inputMaximum(){return function==null?1:function.domain().get(1);}
    private static double cross(Point a,Point b,Point p){return (b.x()-a.x())*(p.y()-a.y())-(b.y()-a.y())*(p.x()-a.x());}
    private Point pixel(Vertex v,double x,double y,double sx,double sy,int rows){
        var p=matrix.apply(v.x,v.y);return new Point((p.x()-x)/sx,rows-(p.y()-y)/sy);
    }
    @Override public RasterImage raster(double x,double y,double width,double height,int columns,int rows,long maxPixels){
        if(columns<=0||rows<=0||(long)columns*rows>Math.min(maxPixels,Integer.MAX_VALUE/4))throw new IllegalArgumentException("limitcheck: mesh raster");
        double sx=width/columns,sy=height/rows;byte[] rgba=new byte[columns*rows*4];long work=0;double[] values=new double[Shading.channels(colorSpace)];
        for(var t:triangles){
            Point a=pixel(t.a,x,y,sx,sy,rows),b=pixel(t.b,x,y,sx,sy,rows),c=pixel(t.c,x,y,sx,sy,rows);
            double det=cross(a,b,c);if(det==0||!Double.isFinite(det))continue;
            int x0=(int)Math.clamp(Math.floor(Math.min(a.x(),Math.min(b.x(),c.x()))),0,columns),x1=(int)Math.clamp(Math.ceil(Math.max(a.x(),Math.max(b.x(),c.x()))),0,columns);
            int y0=(int)Math.clamp(Math.floor(Math.min(a.y(),Math.min(b.y(),c.y()))),0,rows),y1=(int)Math.clamp(Math.ceil(Math.max(a.y(),Math.max(b.y(),c.y()))),0,rows);
            work+=(long)(x1-x0)*(y1-y0);if(work>32_000_000||function!=null&&work*function.estimate()*Shading.channels(colorSpace)>256_000_000L)throw new IllegalArgumentException("limitcheck: mesh raster work");
            for(int j=y0;j<y1;j++)for(int i=x0;i<x1;i++){
                var p=new Point(i+.5,j+.5);double wa=cross(b,c,p)/det,wb=cross(c,a,p)/det,wc=1-wa-wb;
                if(wa< -1e-10||wb< -1e-10||wc< -1e-10)continue;
                int at=(j*columns+i)*4;
                int channels=values.length;
                for(int k=0;k<channels;k++){
                    int ch=k;
                    int field=function==null?ch:0;
                    double v=wa*t.a.values.get(field)+wb*t.b.values.get(field)+wc*t.c.values.get(field);
                    values[k]=Math.clamp(function==null?v:function.component(v,ch),0,1);
                }
                Shading.color(rgba,at,colorSpace,transform,values);
            }
        }
        return RasterImage.takeOwnership(columns,rows,RasterImage.Format.RGBA8,rgba,new Matrix(sx,0,0,-sy,x,y+height),maxPixels);
    }
}
