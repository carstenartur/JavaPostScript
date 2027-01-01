package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * AWT-free stroke expansion. Curves and round joins/caps are polygonal.
 *
 * PLRM §§4.5.1 and 7.5.2 distinguish user-space stroke geometry from device-space adjustment.
 * Section 8.2 (strokepath) describes the resulting outline.
 */
final class PortableStroke {
    private final Drawing drawing;
    private final int max;
    private final double radius,flatness;
    private final Matrix transform;
    private final boolean hairline;
    private final List<Segment> output=new ArrayList<>();
    private long work;
    private final DeviceStroke device;
    private final Runnable charge;
    private record Run(List<Point> points,boolean closed){}
    PortableStroke(Drawing drawing,int max){this(drawing,max,1);}
    // The preview uses a non-scaling, one-device-pixel stroke at width zero.
    PortableStroke(Drawing drawing,int max,double hairlineWidth){
        this(drawing,max,hairlineWidth,null,null);
    }
    PortableStroke(Drawing drawing,int max,Interpreter.RasterDevice raster,Runnable charge){
        this(drawing,max,1/raster.pixelsPerPoint(),raster,charge);
    }
    private PortableStroke(Drawing drawing,int max,double hairlineWidth,Interpreter.RasterDevice raster,Runnable charge){
        this.charge=charge;
        device=raster==null?null:new DeviceStroke(drawing,raster,this::polygon,this::tick);
        this.drawing=drawing;this.max=max;transform=drawing.strokeMatrix();hairline=drawing.lineWidth()==0;radius=hairline?hairlineWidth/2:drawing.lineWidth()/2;
        double scale=Math.hypot(transform.a(),transform.b())+Math.hypot(transform.c(),transform.d());
        double tolerance=raster==null?.05:Math.min(.05,.2/raster.pixelsPerPoint());
        flatness=Math.min(tolerance/scale,radius/16);
        if(!Double.isFinite(radius)||radius<=0||!Double.isFinite(flatness)||flatness<=0)throw new IllegalArgumentException("unsupported: hairline or singular stroke");
    }
    private void tick(){if(charge!=null)charge.run();if(++work>Math.min(500000L,Math.max(4096,16L*max)))throw new IllegalArgumentException("limitcheck: stroke work");}
    List<Segment> outline(){
        double det=transform.a()*transform.d()-transform.b()*transform.c();
        if(det==0||!Double.isFinite(det))throw new IllegalArgumentException("undefinedresult: stroke matrix");
        var inverse=new Matrix(transform.d()/det,-transform.b()/det,-transform.c()/det,transform.a()/det,
            (transform.c()*transform.f()-transform.d()*transform.e())/det,(transform.b()*transform.e()-transform.a()*transform.f())/det);
        var local=new ArrayList<Segment>();
        for(var s:drawing.path()){
            tick();local.add(switch(s){
                case Move m->new Move(apply(inverse,m.point()));
                case Line l->new Line(apply(inverse,l.point()));
                case Curve c->new Curve(apply(inverse,c.first()),apply(inverse,c.second()),apply(inverse,c.end()));
                case Close ignored->new Close();
            });
        }
        var points=new ArrayList<Point>();boolean closed=false;
        for(var s:PathOperations.flatten(local,flatness,this::tick)){
            tick();
            switch(s){
                case Move m->{emit(points,closed);points=new ArrayList<>();points.add(m.point());closed=false;}
                case Line l->points.add(l.point());
                case Close ignored->closed=true;
                case Curve ignored->throw new IllegalStateException("curve not flattened");
            }
        }
        emit(points,closed);
        return List.copyOf(output);
    }
    private static Point apply(Matrix m,Point p){return m.apply(p.x(),p.y());}
    private static Point along(Point p,double dx,double dy,double t){return new Point(p.x()+dx*t,p.y()+dy*t);}
    private static double distance(Point a,Point b){return Math.hypot(b.x()-a.x(),b.y()-a.y());}
    private void polygon(List<Point> points){
        if(points.size()<3)return;
        if(output.size()+points.size()+1>max)throw new IllegalArgumentException("limitcheck: stroke outline");
        var first=points.getFirst();double area=0;
        for(int i=1;i<points.size()-1;i++){
            Point p=points.get(i),q=points.get(i+1);area+=(p.x()-first.x())*(q.y()-first.y())-(p.y()-first.y())*(q.x()-first.x());
        }
        if(area==0)return;
        output.add(new Move(hairline?first:apply(transform,first)));
        for(int j=1;j<points.size();j++){var p=points.get(area>0?j:points.size()-j);output.add(new Line(hairline?p:apply(transform,p)));}
        output.add(new Close());
    }
    private void disk(Point p){
        double angle=Math.acos(Math.clamp(1-(hairline?.05:flatness)/radius,-1,1));
        int n=(int)Math.max(8,Math.ceil(Math.PI/angle));
        if(n>256)throw new IllegalArgumentException("limitcheck: round stroke outline");
        var ring=new ArrayList<Point>(n);
        for(int i=0;i<n;i++){double a=2*Math.PI*i/n;ring.add(along(p,Math.cos(a),Math.sin(a),radius));}
        polygon(ring);
    }
    private void emit(List<Point> points,boolean closed){
        if(points.size()<2)return;
        var clean=new ArrayList<Point>();
        for(var p:points)if(clean.isEmpty()||!clean.getLast().equals(p))clean.add(p);
        if(closed&&clean.size()>1&&clean.getFirst().equals(clean.getLast()))clean.removeLast();
        if(clean.size()==1){if(drawing.lineCap()==1&&!closed)disk(hairline?apply(transform,clean.getFirst()):clean.getFirst());return;}
        if(drawing.dash().isEmpty())solid(new Run(clean,closed));
        else dashed(clean,closed);
    }
    private void dashed(List<Point> points,boolean closed){
        var pattern=new ArrayList<>(drawing.dash());
        if(pattern.size()%2!=0)pattern.addAll(List.copyOf(pattern));
        double period=0;for(double d:pattern){if(d<0||!Double.isFinite(d))throw new IllegalArgumentException("rangecheck: dash");period+=d;}
        if(period<=0||!Double.isFinite(period))throw new IllegalArgumentException("rangecheck: dash");
        double phase=(drawing.dashOffset()%period+period)%period;
        int index=0;
        while(phase>0&&phase>=pattern.get(index)){tick();phase-=pattern.get(index);index=(index+1)%pattern.size();}
        double left=pattern.get(index)-phase;
        var runs=new ArrayList<Run>();var active=new ArrayList<Point>();
        boolean seamOn=index%2==0&&left>0;
        int count=closed?points.size():points.size()-1;
        for(int segment=0;segment<count;segment++){
            Point a=points.get(segment),b=points.get((segment+1)%points.size());
            double length=distance(a,b),ux=(b.x()-a.x())/length,uy=(b.y()-a.y())/length,at=0;
            while(at<length){
                tick();var here=along(a,ux,uy,at);
                if(left<=0){
                    if(index%2==0){
                        if(!active.isEmpty()){runs.add(new Run(active,false));active=new ArrayList<>();}
                        else if(pattern.get(index)==0&&drawing.lineCap()==1)disk(hairline?apply(transform,here):here);
                    }
                    index=(index+1)%pattern.size();left=pattern.get(index);continue;
                }
                double take=Math.min(left,length-at),next=at+take;
                if(next<=at)throw new IllegalArgumentException("limitcheck: dash precision");
                if(index%2==0){
                    if(active.isEmpty())active.add(here);
                    active.add(next>=length?b:along(a,ux,uy,next));
                }
                at=next;left-=take;
            }
        }
        boolean seamEnd=!active.isEmpty();
        if(seamEnd)runs.add(new Run(active,false));
        if(closed&&seamOn&&seamEnd&&!runs.isEmpty()){
            if(runs.size()==1){
                var all=new ArrayList<>(runs.getFirst().points);if(all.getLast().equals(all.getFirst()))all.removeLast();
                runs.set(0,new Run(all,true));
            }else{
                var tail=new ArrayList<>(runs.removeLast().points);
                var head=runs.getFirst().points;
                if(tail.getLast().equals(head.getFirst()))tail.addAll(head.subList(1,head.size()));else tail.addAll(head);
                runs.set(0,new Run(tail,false));
            }
        }
        for(var run:runs)solid(run);
    }
    private void solid(Run run){
        List<Point> p=hairline?run.points.stream().map(point->apply(transform,point)).toList():run.points;int n=p.size();if(n<2)return;
        if(device!=null){device.solid(p,run.closed);return;}
        int count=run.closed?n:n-1;
        for(int i=0;i<count;i++){
            tick();Point a=p.get(i),b=p.get((i+1)%n);double length=distance(a,b);if(length==0)continue;
            double ux=(b.x()-a.x())/length,uy=(b.y()-a.y())/length;
            if(!run.closed&&drawing.lineCap()==2){
                if(i==0)a=along(a,ux,uy,-radius);
                if(i==count-1)b=along(b,ux,uy,radius);
            }
            polygon(List.of(along(a,uy,-ux,radius),along(b,uy,-ux,radius),along(b,-uy,ux,radius),along(a,-uy,ux,radius)));
        }
        if(!run.closed&&drawing.lineCap()==1){disk(p.getFirst());disk(p.getLast());}
        for(int i=run.closed?0:1;i<(run.closed?n:n-1);i++){
            tick();join(p.get((i+n-1)%n),p.get(i),p.get((i+1)%n));
        }
    }
    private void join(Point a,Point p,Point b){
        double la=distance(a,p),lb=distance(p,b);if(la==0||lb==0)return;
        double ux=(p.x()-a.x())/la,uy=(p.y()-a.y())/la,vx=(b.x()-p.x())/lb,vy=(b.y()-p.y())/lb;
        double cross=ux*vy-uy*vx;
        if(drawing.lineJoin()==1){if(cross!=0||ux*vx+uy*vy<0)disk(p);return;}
        if(Math.abs(cross)<1e-14)return;
        double side=Math.copySign(1,cross);
        Point o0=along(p,uy,-ux,radius*side),o1=along(p,vy,-vx,radius*side);
        if(drawing.lineJoin()==0){
            double t=((o1.x()-o0.x())*vy-(o1.y()-o0.y())*vx)/cross;
            Point m=along(o0,ux,uy,t);
            if(distance(m,p)<=radius*drawing.miterLimit()){polygon(List.of(p,o0,m,o1));return;}
        }
        polygon(List.of(p,o0,o1));
    }
}
