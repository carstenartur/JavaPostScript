package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;

import static io.github.carstenartur.postscript.GraphicsModel.*;

/** PLRM §7.5.2. Fit stroke widths at the specified raster resolution. */
record StrokeAdjustment(List<Segment> path,double width) {
    // All coordinates are in page points. The origin of the raster can be
    // fractional. Odd widths put the center on a pixel center, even widths
    // on a pixel boundary. Keep open ends fixed along the tangent.
    private static double align(double x,double origin,double scale,double phase){
        double u=(x-origin)*scale;
        return origin+(Math.floor(u-phase+.5)+phase)/scale;
    }

    private static boolean circular(Matrix pen,double sx,double sy){
        return PsNumbers.equal(sx,sy)&&PsNumbers.equal(pen.a()*pen.c()+pen.b()*pen.d(),0);
    }
    static boolean compoundPen(List<Segment> path,Matrix pen){
        if(path.size()==2&&path.getFirst() instanceof Move&&path.getLast() instanceof Line)return false;
        double determinant=pen.a()*pen.d()-pen.b()*pen.c();
        return Math.abs(determinant)>0&&Double.isFinite(determinant)
                &&!circular(pen,Math.hypot(pen.a(),pen.b()),Math.hypot(pen.c(),pen.d()));
    }

    static StrokeAdjustment fit(List<Segment> path,double width,Matrix pen,Interpreter.RasterDevice raster,Runnable tick){
        double scale=raster.pixelsPerPoint();
        double sx=Math.hypot(pen.a(),pen.b()),sy=Math.hypot(pen.c(),pen.d());
        if(!circular(pen,sx,sy)){
            // For a straight centerline the support of an elliptical pen
            // along the device normal n is proportional to |transpose(M)n|.
            // Adjusting width alone leaves the dash metric and CTM intact.
            if(path.size()!=2||!(path.get(0) instanceof Move start)||!(path.get(1) instanceof Line end))
                return null;
            double dx=end.point().x()-start.point().x(),dy=end.point().y()-start.point().y();
            double len=Math.hypot(dx,dy);
            if(!(len>0)||!Double.isFinite(len))return null;
            double nx=-dy/len,ny=dx/len;
            sx=Math.hypot(pen.a()*nx+pen.b()*ny,pen.c()*nx+pen.d()*ny);
        }
        if(!(sx>0)||!Double.isFinite(sx))return null;
        double requested=width*sx*scale;
        if(!Double.isFinite(requested)||requested>Integer.MAX_VALUE)return null;
        int pixels=Math.max(1,(int)Math.floor(requested+.5));
        double adjusted=pixels/(sx*scale);
        if(!Double.isFinite(adjusted)||adjusted<=0)return null;
        double phase=(pixels&1)*.5;
        var adjustedPath=new ArrayList<Segment>(path.size());
        for(int start=0;start<path.size();){
            if(!(path.get(start) instanceof Move first))return null;
            int end=start+1;
            while(end<path.size()&&(path.get(end) instanceof Line||path.get(end) instanceof Curve)){
                tick.run();
                end++;
            }
            boolean closed=end<path.size()&&path.get(end) instanceof Close;
            var last=point(path.get(end-1));
            boolean repeated=closed&&end>start+1&&last.equals(first.point());
            for(int i=start;i<end;i++){
                tick.run();
                var segment=path.get(i);
                Point anchor=point(segment);
                // Only an axis-aligned tangent has a preferred grid phase.
                // Repeated endpoints on closed cubics share both tangents.
                Point before=i>start?incoming(path,i):repeated?incoming(path,end-1):closed?last:null;
                Point after=i+1<end?outgoing(path,i+1):repeated?outgoing(path,start+1):closed?first.point():null;
                double x=anchor.x(),y=anchor.y();
                if(vertical(anchor,before)||vertical(anchor,after))x=align(x,raster.x(),scale,phase);
                if(horizontal(anchor,before)||horizontal(anchor,after))y=align(y,raster.y(),scale,phase);
                if(!Double.isFinite(x)||!Double.isFinite(y))return null;
                Point fitted=new Point(x,y);
                if(segment instanceof Curve c){
                    // Translate each handle with its anchor to preserve the
                    // two endpoint derivatives, including at a smooth join.
                    Point a=translate(c.first(),point(path.get(i-1)),point(adjustedPath.getLast()));
                    Point b=translate(c.second(),anchor,fitted);
                    if(!finite(a)||!finite(b))return null;
                    adjustedPath.add(new Curve(a,b,fitted));
                }else adjustedPath.add(i==start?new Move(fitted):new Line(fitted));
            }
            if(closed)adjustedPath.add(path.get(end++));
            start=end;
        }
        return new StrokeAdjustment(adjustedPath,adjusted);
    }

    private static Point point(Segment s){
        if(s instanceof Move move)return move.point();
        if(s instanceof Curve curve)return curve.end();
        return ((Line)s).point();
    }
    private static Point incoming(List<Segment> path,int i){
        return path.get(i) instanceof Curve c?c.second():point(path.get(i-1));
    }
    private static Point outgoing(List<Segment> path,int i){
        return path.get(i) instanceof Curve c?c.first():point(path.get(i));
    }
    private static boolean vertical(Point a,Point b){
        return b!=null&&PsNumbers.equal(a.x(),b.x())&&!PsNumbers.equal(a.y(),b.y());
    }
    private static boolean horizontal(Point a,Point b){
        return b!=null&&PsNumbers.equal(a.y(),b.y())&&!PsNumbers.equal(a.x(),b.x());
    }
    private static Point translate(Point p,Point from,Point to){
        return new Point(p.x()+(to.x()-from.x()),p.y()+(to.y()-from.y()));
    }
    private static boolean finite(Point p){return Double.isFinite(p.x())&&Double.isFinite(p.y());}
}
