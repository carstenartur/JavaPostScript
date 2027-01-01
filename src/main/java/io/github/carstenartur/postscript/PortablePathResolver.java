package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Bounded, AWT-free polygon arrangement for clip intersection.
 * Curves are flattened in page coordinates to a 0.05-point tolerance.
 * The boundary, not the interior tessellation, is reconstructed.
 *
 * PLRM §4.4.2 and §8.2 (clippath) specify the effective region. The polygon arrangement and
 * flattening tolerance are local implementation choices.
 */
public final class PortablePathResolver implements ClipPathResolver {
    private static final double FLATNESS=.05;
    private static final class Work {
        long left;
        Work(int max){left=Math.max(4096,2048L*max);}
        void tick(){if(--left<0)throw new IllegalArgumentException("limitcheck: portable geometry work");}
    }
    private record Edge(Point a,Point b,List<Double> cuts) {
        Edge(Point a,Point b){this(a,b,new ArrayList<>(List.of(0d,1d)));}
        double dx(){return b.x()-a.x();}
        double dy(){return b.y()-a.y();}
        double length(){return Math.hypot(dx(),dy());}
        Point at(double t){return new Point(a.x()+t*dx(),a.y()+t*dy());}
    }
    private record Layer(List<Edge> edges,boolean evenOdd){}
    private record Link(int from,int to){}
    private record Cell(long x,long y){}
    private static final class Nodes {
        final double tolerance;
        final List<Point> points=new ArrayList<>();
        final Map<Cell,List<Integer>> cells=new HashMap<>();
        Nodes(double tolerance){this.tolerance=tolerance;}
        int find(Point p){
            long x=Math.round(p.x()/tolerance),y=Math.round(p.y()/tolerance);
            for(int dx=-1;dx<=1;dx++)for(int dy=-1;dy<=1;dy++){
                var nearby=cells.get(new Cell(x+dx,y+dy));if(nearby==null)continue;
                for(int id:nearby){var q=points.get(id);if(Math.hypot(q.x()-p.x(),q.y()-p.y())<=tolerance)return id;}
            }
            int id=points.size();points.add(p);cells.computeIfAbsent(new Cell(x,y),unused->new ArrayList<>()).add(id);return id;
        }
    }
    @Override public List<Segment> resolve(Clip clip,List<Segment> devicePath,int maxSegments){
        var work=new Work(maxSegments);var layers=new ArrayList<Layer>();
        layers.add(layer(devicePath,false,work,maxSegments));
        for(var c=clip;c!=null;c=c.parent()){
            if(layers.size()>=128)throw new IllegalArgumentException("limitcheck: clip depth");
            layers.add(layer(c.path(),c.evenOdd(),work,maxSegments));
        }
        return boundary(layers,maxSegments,work);
    }
    @Override public List<Segment> stroke(Drawing drawing,int maxSegments){
        return new PortableStroke(drawing,maxSegments).outline();
    }
    @Override public List<Segment> strokeBoundary(Drawing drawing,int maxSegments){
        var work=new Work(maxSegments);return boundary(List.of(layer(stroke(drawing,maxSegments),false,work,maxSegments)),maxSegments,work);
    }
    private static Layer layer(List<Segment> path,boolean evenOdd,Work work,int max){
        var edges=new ArrayList<Edge>();Point cursor=null,start=null;
        int[] flattenWork={0};
        for(var s:PathOperations.flatten(path,FLATNESS,()->{work.tick();if(++flattenWork[0]>Math.max(1024,16L*max))throw new IllegalArgumentException("limitcheck: clip flattening");})){
            work.tick();
            switch(s){
                case Move m->{add(edges,cursor,start);cursor=start=m.point();}
                case Line l->{add(edges,cursor,l.point());cursor=l.point();}
                case Close ignored->{add(edges,cursor,start);cursor=start;}
                case Curve ignored->throw new IllegalStateException("curve not flattened");
            }
            if(edges.size()>max)throw new IllegalArgumentException("limitcheck: portable geometry edges");
        }
        add(edges,cursor,start);return new Layer(edges,evenOdd);
    }
    private static void add(List<Edge> edges,Point a,Point b){if(a!=null&&b!=null&&!a.equals(b))edges.add(new Edge(a,b));}
    private static double cross(double ax,double ay,double bx,double by){return ax*by-ay*bx;}
    private static void cut(Edge e,double t,double tolerance){if(t>=-tolerance&&t<=1+tolerance)e.cuts.add(Math.clamp(t,0,1));}
    private static void split(Edge a,Edge b,double epsilon){
        double x=b.a.x()-a.a.x(),y=b.a.y()-a.a.y(),d=cross(a.dx(),a.dy(),b.dx(),b.dy());
        double al=a.length(),bl=b.length();
        if(Math.abs(d)>1e-13*al*bl){
            double t=cross(x,y,b.dx(),b.dy())/d,u=cross(x,y,a.dx(),a.dy())/d;
            if(t>=-epsilon/al&&t<=1+epsilon/al&&u>=-epsilon/bl&&u<=1+epsilon/bl){cut(a,t,epsilon/al);cut(b,u,epsilon/bl);}
        }else if(Math.abs(cross(x,y,a.dx(),a.dy()))<=epsilon*al){
            // A collinear overlap is split at both original endpoint pairs.
            cut(a,project(a,b.a),epsilon/al);cut(a,project(a,b.b),epsilon/al);
            cut(b,project(b,a.a),epsilon/bl);cut(b,project(b,a.b),epsilon/bl);
        }
    }
    private static double project(Edge e,Point p){double l=e.length();return ((p.x()-e.a.x())*(e.dx()/l)+(p.y()-e.a.y())*(e.dy()/l))/l;}
    private static double distance(Edge e,Point p){var q=e.at(Math.clamp(project(e,p),0,1));return Math.hypot(q.x()-p.x(),q.y()-p.y());}
    private static boolean inside(List<Layer> layers,Point p,Work work){
        for(var layer:layers){
            int winding=0;
            for(var e:layer.edges){
                work.tick();
                double ay=e.a.y(),by=e.b.y();
                if(ay<=p.y()&&by>p.y()||by<=p.y()&&ay>p.y()){
                    double side=cross(e.dx(),e.dy(),p.x()-e.a.x(),p.y()-ay);
                    if(by>ay&&side>0)winding++;
                    if(by<ay&&side<0)winding--;
                }
            }
            if(layer.evenOdd?(winding&1)==0:winding==0)return false;
        }
        return true;
    }
    private static List<Segment> boundary(List<Layer> layers,int max,Work work){
        var edges=new ArrayList<Edge>();double scale=1;
        for(var layer:layers){
            if(layer.edges.isEmpty())return List.of();
            for(var e:layer.edges){
                if(edges.size()>=Math.min(max,2048))throw new IllegalArgumentException("limitcheck: portable geometry edges");
                edges.add(e);scale=Math.max(scale,Math.max(Math.abs(e.a.x()),Math.abs(e.a.y())));
                scale=Math.max(scale,Math.max(Math.abs(e.b.x()),Math.abs(e.b.y())));
            }
        }
        if(!Double.isFinite(scale))throw new IllegalArgumentException("undefinedresult: clip coordinates");
        double epsilon=Math.max(1e-10,32*Math.ulp(scale));var nodes=new Nodes(epsilon*4);
        long cuts=0;
        for(int i=0;i<edges.size();i++)for(int j=i+1;j<edges.size();j++){
            work.tick();var a=edges.get(i);var b=edges.get(j);int before=a.cuts.size()+b.cuts.size();
            split(a,b,epsilon);cuts+=a.cuts.size()+b.cuts.size()-before;
            if(cuts>Math.max(4096,8L*max))throw new IllegalArgumentException("limitcheck: clip intersections");
        }
        var links=new ArrayList<Link>();Set<Link> seen=new HashSet<>();
        for(var e:edges){
            e.cuts.sort(Double::compare);
            for(int i=1;i<e.cuts.size();i++){
                work.tick();Point a=e.at(e.cuts.get(i-1)),b=e.at(e.cuts.get(i));
                double dx=b.x()-a.x(),dy=b.y()-a.y(),length=Math.hypot(dx,dy);
                if(length<=epsilon*8)continue;
                var m=new Point(a.x()+dx/2,a.y()+dy/2);
                // Probe both sides without crossing any other non-coincident edge.
                double step=Math.min(length/32,FLATNESS/8);
                for(var other:edges){
                    work.tick();double distance=distance(other,m);
                    if(distance>epsilon*2)step=Math.min(step,distance/4);
                }
                if(step<=epsilon*2)throw new IllegalArgumentException("limitcheck: clip precision");
                double nx=-dy/length*step,ny=dx/length*step;
                boolean left=inside(layers,new Point(m.x()+nx,m.y()+ny),work);
                boolean right=inside(layers,new Point(m.x()-nx,m.y()-ny),work);
                if(left==right)continue;
                int u=nodes.find(left?a:b),v=nodes.find(left?b:a);
                if(u==v)continue;
                var link=new Link(u,v);
                if(seen.contains(new Link(v,u)))throw new IllegalArgumentException("limitcheck: inconsistent clip boundary");
                if(seen.add(link)){
                    if(links.size()>=max)throw new IllegalArgumentException("limitcheck: clip boundary");
                    links.add(link);
                }
            }
        }
        Map<Integer,List<Integer>> outgoing=new HashMap<>();
        for(int i=0;i<links.size();i++)outgoing.computeIfAbsent(links.get(i).from,unused->new ArrayList<>()).add(i);
        var used=new boolean[links.size()];var result=new ArrayList<Segment>();
        for(int i=0;i<links.size();i++){
            if(used[i])continue;
            int start=links.get(i).from,next=i;
            result.add(new Move(nodes.points.get(start)));
            while(true){
                work.tick();if(used[next])throw new IllegalArgumentException("limitcheck: open clip boundary");
                used[next]=true;int at=links.get(next).to;
                if(at==start){result.add(new Close());break;}
                result.add(new Line(nodes.points.get(at)));
                var candidates=outgoing.get(at);next=-1;
                if(candidates!=null)for(int candidate:candidates){work.tick();if(!used[candidate]){next=candidate;break;}}
                if(next<0)throw new IllegalArgumentException("limitcheck: open clip boundary");
                if(result.size()>=max)throw new IllegalArgumentException("limitcheck: clip boundary");
            }
        }
        if(result.size()>max)throw new IllegalArgumentException("limitcheck: clip boundary");
        return List.copyOf(result);
    }
}
