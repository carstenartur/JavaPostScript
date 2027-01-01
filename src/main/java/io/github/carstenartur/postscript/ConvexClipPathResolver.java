package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Exact polygonal clip intersections for the portable renderer. Curves,
 * multiple contours, and concave clips require a general geometry provider.
 *
 * PLRM §4.4.2 defines clipping as intersection. This provider handles a convex subset of the
 * geometry needed by clippath (§8.2).
 */
public final class ConvexClipPathResolver implements ClipPathResolver {
    @Override public List<Segment> resolve(Clip clip,List<Segment> devicePath,int maxSegments){
        List<Point> output=polygon(devicePath,maxSegments);
        long work=0;
        for(var c=clip;c!=null;c=c.parent()){
            if(output.isEmpty())return List.of();
            var boundary=polygon(c.path(),maxSegments);
            if(boundary.size()<3)return List.of();
            double orientation=orientation(boundary);
            if(orientation==0)return List.of();
            for(int j=0;j<boundary.size();j++){
                Point a=boundary.get(j),b=boundary.get((j+1)%boundary.size());
                if(output.isEmpty())return List.of();
                if((work+=output.size())>Math.max(4096,16L*maxSegments))throw new IllegalArgumentException("limitcheck: clip geometry");
                var next=new ArrayList<Point>();Point previous=output.getLast();
                double dp=orientation*GraphicsModel.cross(a,b,previous);
                for(Point point:output){
                    double d=orientation*GraphicsModel.cross(a,b,point);
                    if((dp>=0)!=(d>=0)){
                        double t=dp/(dp-d);
                        next.add(new Point(previous.x()+t*(point.x()-previous.x()),previous.y()+t*(point.y()-previous.y())));
                    }
                    if(d>=0)next.add(point);
                    if(next.size()>maxSegments)throw new IllegalArgumentException("limitcheck: clip geometry");
                    previous=point;dp=d;
                }
                output=next;
            }
        }
        if(output.size()<3)return List.of();
        var segments=new ArrayList<Segment>();segments.add(new Move(output.getFirst()));
        for(int i=1;i<output.size();i++)segments.add(new Line(output.get(i)));
        segments.add(new Close());return List.copyOf(segments);
    }
    private static double orientation(List<Point> p){
        double sign=0;int n=p.size();
        for(int i=0;i<n;i++){
            double c=GraphicsModel.cross(p.get(i),p.get((i+1)%n),p.get((i+2)%n));
            if(c==0)continue;
            if(sign==0)sign=Math.signum(c);else if(sign*c<0)throw new IllegalArgumentException("unsupported: concave clip");
        }
        // Reject star/self-intersecting paths even if every turn has the same sign.
        if(n>256)throw new IllegalArgumentException("limitcheck: convex clip vertices");
        for(int i=0;i<n;i++)for(var v:p)if(sign*GraphicsModel.cross(p.get(i),p.get((i+1)%n),v)<0)throw new IllegalArgumentException("unsupported: nonconvex clip");
        return sign;
    }
    private static List<Point> polygon(List<Segment> segments,int max){
        if(segments.size()>Math.min(max,257))throw new IllegalArgumentException("limitcheck: convex clip vertices");
        var p=new ArrayList<Point>();boolean moved=false,closed=false;
        for(var s:segments)switch(s){
            case Move m -> {if(moved)throw new IllegalArgumentException("unsupported: multiple clip contours");p.add(m.point());moved=true;}
            case Line l -> {if(!moved||closed)throw new IllegalArgumentException("unsupported: clip path");if(!p.getLast().equals(l.point()))p.add(l.point());}
            case Close ignored -> closed=true;
            case Curve ignored -> throw new IllegalArgumentException("unsupported: curved clip");
        }
        if(p.size()>1&&p.getFirst().equals(p.getLast()))p.removeLast();
        if(p.size()>=3)orientation(p);
        return p;
    }
}
