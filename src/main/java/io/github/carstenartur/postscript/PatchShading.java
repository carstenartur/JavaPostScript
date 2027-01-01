package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Coons (12 control points) and tensor-product (16 control points) patches.
 * The boundary points are in PostScript/PDF order; corner colors use the same order.
 *
 * PLRM §4.9.3, Figs. 4.16–4.20 and Tables 4.18–4.19 specify the boundary traversal and which
 * control points a patch can reuse from its predecessor.
 */
public record PatchShading(int type,String colorSpace,List<Patch> patches,ContinuousShading.Function function,Matrix matrix,CmykColorTransform transform) implements Shading {
    public record Patch(List<Point> points,List<List<Double>> colors){
        public Patch {points=List.copyOf(points);colors=List.copyOf(colors.stream().map(List::copyOf).toList());}
    }
    public PatchShading {patches=List.copyOf(patches);}
    public int channels(){return function!=null?1:Shading.channels(colorSpace);}
    public List<Double> decode(){
        double minX=Double.POSITIVE_INFINITY,maxX=-minX,minY=minX,maxY=-minX;
        double low=function==null?0:function.domain().getFirst(),high=function==null?1:function.domain().get(1);
        for(var patch:patches){
            for(var p:patch.points){minX=Math.min(minX,p.x());maxX=Math.max(maxX,p.x());minY=Math.min(minY,p.y());maxY=Math.max(maxY,p.y());}
            if(function!=null)for(var c:patch.colors){low=Math.min(low,c.getFirst());high=Math.max(high,c.getFirst());}
        }
        var values=new ArrayList<>(List.of(minX,upper(minX,maxX),minY,upper(minY,maxY)));
        for(int i=0;i<channels();i++){values.add(low);values.add(upper(low,high));}
        return List.copyOf(values);
    }
    private static double upper(double a,double b){
        double v=a==b?Math.nextUp(a):b;
        if(!Double.isFinite(v-a)||v<=a)throw new IllegalArgumentException("rangecheck: patch decode");
        return v;
    }
    private static double[] weights(double t){double s=1-t;return new double[]{s*s*s,3*s*s*t,3*s*t*t,t*t*t};}
    private static Point curve(List<Point> p,int a,int b,int c,int d,double[] w){
        Point q=p.get(a),r=p.get(b),s=p.get(c),t=p.get(d);
        return new Point(q.x()*w[0]+r.x()*w[1]+s.x()*w[2]+t.x()*w[3],q.y()*w[0]+r.y()*w[1]+s.y()*w[2]+t.y()*w[3]);
    }
    private static final int[][] GRID={{0,1,2,3},{11,12,13,4},{10,15,14,5},{9,8,7,6}};
    private Point point(Patch patch,double u,double v){
        var p=patch.points;var a=weights(u);var b=weights(v);
        if(type==7){
            double x=0,y=0;
            for(int i=0;i<4;i++)for(int j=0;j<4;j++){var q=p.get(GRID[i][j]);double w=a[i]*b[j];x+=q.x()*w;y+=q.y()*w;}
            return new Point(x,y);
        }
        Point left=curve(p,0,1,2,3,b),right=curve(p,9,8,7,6,b),bottom=curve(p,0,11,10,9,a),top=curve(p,3,4,5,6,a);
        double[] w={(1-u)*(1-v),(1-u)*v,u*v,u*(1-v)};
        double x=left.x()*(1-u)+right.x()*u+bottom.x()*(1-v)+top.x()*v;
        double y=left.y()*(1-u)+right.y()*u+bottom.y()*(1-v)+top.y()*v;
        for(int k=0;k<4;k++){x-=p.get(3*k).x()*w[k];y-=p.get(3*k).y()*w[k];}
        return new Point(x,y);
    }
    private MeshShading.Vertex vertex(Patch patch,double u,double v){
        var p=point(patch,u,v);var values=new ArrayList<Double>(channels());
        for(int ch=0;ch<channels();ch++){
            var c=patch.colors;values.add((1-u)*((1-v)*c.get(0).get(ch)+v*c.get(1).get(ch))+u*(v*c.get(2).get(ch)+(1-v)*c.get(3).get(ch)));
        }
        return new MeshShading.Vertex(p.x(),p.y(),values);
    }
    @Override public RasterImage raster(double x,double y,double width,double height,int columns,int rows,long maxPixels){
        // A common mesh step keeps shared boundaries identical. Bound triangle allocation.
        if(patches.size()>1024)throw new IllegalArgumentException("limitcheck: patch raster count");
        RasterImage.checkRasterSize(columns,rows,maxPixels,"mesh");
        int n=Math.min(64,Math.max(8,Math.max(columns,rows)/8));
        n=Math.min(n,(int)Math.sqrt(131072.0/(2*patches.size())));
        if(n<4)throw new IllegalArgumentException("limitcheck: patch raster triangles");
        var triangles=new ArrayList<MeshShading.Triangle>();
        for(var patch:patches){
            var grid=new MeshShading.Vertex[n+1][n+1];
            for(int i=0;i<=n;i++)for(int j=0;j<=n;j++)grid[i][j]=vertex(patch,i/(double)n,j/(double)n);
            for(int i=0;i<n;i++)for(int j=0;j<n;j++){
                var a=grid[i][j];var b=grid[i+1][j];var c=grid[i+1][j+1];var d=grid[i][j+1];
                triangles.add(new MeshShading.Triangle(a,b,c));triangles.add(new MeshShading.Triangle(a,c,d));
            }
        }
        return new MeshShading(colorSpace,triangles,function,matrix,transform).raster(x,y,width,height,columns,rows,maxPixels);
    }
}
