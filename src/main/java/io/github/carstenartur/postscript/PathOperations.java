package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Page-space path algorithms, without a renderer or AWT dependency.
 *
 * PLRM §4.4.1 defines subpath boundaries. Section 8.2 (reversepath and flattenpath) describes the
 * two transformations on the current path.
 */
final class PathOperations {
    private PathOperations(){}
    static List<Segment> normalize(List<Segment> path,Runnable tick){
        var out=new ArrayList<Segment>();Point start=null;boolean closed=false;
        for(var segment:path){
            tick.run();
            if(segment instanceof Move m){
                if(!out.isEmpty()&&out.getLast() instanceof Move)out.removeLast();
                out.add(m);start=m.point();closed=false;
            }else if(segment instanceof Close){
                if(!closed&&start!=null){out.add(segment);closed=true;}
            }else{
                if(closed){out.add(new Move(start));closed=false;}
                out.add(segment);
            }
        }
        return out;
    }
    private record Edge(Point from,Segment segment){}
    private record Subpath(Point end,List<Edge> edges,boolean closed){}
    static List<Segment> reverse(List<Segment> source,Runnable tick){
        var groups=new ArrayList<Subpath>();var edges=new ArrayList<Edge>();Point cursor=null;boolean closed=false;
        for(var segment:normalize(source,tick)){
            tick.run();
            switch(segment){
                case Move m->{if(cursor!=null)groups.add(new Subpath(cursor,edges,closed));cursor=m.point();edges=new ArrayList<>();closed=false;}
                case Line l->{edges.add(new Edge(cursor,l));cursor=l.point();}
                case Curve c->{edges.add(new Edge(cursor,c));cursor=c.end();}
                case Close ignored->closed=true;
            }
        }
        if(cursor!=null)groups.add(new Subpath(cursor,edges,closed));
        var result=new ArrayList<Segment>();
        for(int i=groups.size()-1;i>=0;i--){
            var group=groups.get(i);tick.run();result.add(new Move(group.end()));
            for(int j=group.edges().size()-1;j>=0;j--){
                tick.run();var edge=group.edges().get(j);
                result.add(edge.segment() instanceof Curve c?new Curve(c.second(),c.first(),edge.from()):new Line(edge.from()));
            }
            if(group.closed())result.add(new Close());
        }
        return result;
    }
    static List<Segment> flatten(List<Segment> source,double flatness,Runnable tick){
        var result=new ArrayList<Segment>();Point cursor=null,start=null;
        for(Segment segment:normalize(source,tick)){
            tick.run();
            switch(segment){
                case Move m->{cursor=m.point();start=cursor;result.add(m);}
                case Line l->{cursor=l.point();result.add(l);}
                case Curve c->{subdivide(cursor,c.first(),c.second(),c.end(),flatness,0,tick,result);cursor=c.end();}
                case Close c->{cursor=start;result.add(c);}
            }
        }
        return result;
    }
    private static Point middle(Point a,Point b){return new Point(a.x()/2+b.x()/2,a.y()/2+b.y()/2);}
    private static double distance(Point p,Point a,Point b){
        double dx=b.x()-a.x(),dy=b.y()-a.y(),length=Math.hypot(dx,dy);
        if(length==0)return Math.hypot(p.x()-a.x(),p.y()-a.y());
        double ux=dx/length,uy=dy/length;
        double t=Math.clamp((p.x()-a.x())*ux+(p.y()-a.y())*uy,0,length);
        return Math.hypot(p.x()-(a.x()+t*ux),p.y()-(a.y()+t*uy));
    }
    private static void subdivide(Point a,Point b,Point c,Point d,double flatness,int depth,Runnable tick,List<Segment> out){
        tick.run();if(distance(b,a,d)<=flatness&&distance(c,a,d)<=flatness){out.add(new Line(d));return;}
        if(depth>=32)throw new IllegalArgumentException("limitcheck: curve subdivision");
        Point ab=middle(a,b),bc=middle(b,c),cd=middle(c,d),abc=middle(ab,bc),bcd=middle(bc,cd),m=middle(abc,bcd);
        subdivide(a,ab,abc,m,flatness,depth+1,tick,out);subdivide(m,bcd,cd,d,flatness,depth+1,tick,out);
    }
}
