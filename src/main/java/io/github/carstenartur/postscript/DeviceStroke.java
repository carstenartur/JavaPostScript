package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/** PLRM §7.5.2. Fit a dashed run under an affine pen after splitting in user space. */
final class DeviceStroke {
    private final Drawing drawing;
    private final Matrix matrix,inverse;
    private final Interpreter.RasterDevice raster;
    private final Consumer<List<Point>> emit;
    private final Runnable tick;
    private final double determinant;
    private record Edge(Point a,Point b,double x,double y,double radius){
        Point offset(Point p,double side){return move(p,y,-x,radius*side);}
    }

    DeviceStroke(Drawing drawing,Interpreter.RasterDevice raster,Consumer<List<Point>> emit,Runnable tick){
        this.drawing=drawing;
        this.matrix=drawing.lineWidth()==0?Matrix.identity():drawing.strokeMatrix();
        inverse=matrix.inverse();
        determinant=Math.abs(matrix.a()*matrix.d()-matrix.b()*matrix.c());
        this.raster=raster;
        this.emit=emit;
        this.tick=tick;
    }

    private static Point move(Point p,double x,double y,double amount){
        return new Point(p.x()+x*amount,p.y()+y*amount);
    }
    private static double distance(Point p,Point q){
        return Math.hypot(p.x()-q.x(),p.y()-q.y());
    }

    // Only the normal is quantized. A shared vertex gets both constraints
    // when it is a corner. An open dash end keeps its tangential position.
    private double snap(double value,double origin,double support){
        double scale=raster.pixelsPerPoint();
        double pixels=Math.max(1,Math.floor(drawing.lineWidth()*support*scale+.5));
        double phase=(pixels%2)*.5;
        return origin+(Math.floor((value-origin)*scale-phase+.5)+phase)/scale;
    }
    private Point vertex(List<Point> points,int i,boolean closed){
        var p=points.get(i);
        var page=matrix.apply(p.x(),p.y());
        double x=page.x(),y=page.y();
        for(int step=-1;step<=1;step+=2){
            int index=i+step;
            if(!closed&&(index<0||index>=points.size()))continue;
            Point q=points.get((index+points.size())%points.size());
            var neighbor=matrix.apply(q.x(),q.y());
            if(PsNumbers.equal(page.x(),neighbor.x()))
                x=snap(page.x(),raster.x(),Math.hypot(matrix.a(),matrix.c()));
            if(PsNumbers.equal(page.y(),neighbor.y()))
                y=snap(page.y(),raster.y(),Math.hypot(matrix.b(),matrix.d()));
        }
        // Transform just the displacement to avoid losing small runs at a large origin.
        double dx=x-page.x(),dy=y-page.y();
        return new Point(p.x()+inverse.a()*dx+inverse.c()*dy,p.y()+inverse.b()*dx+inverse.d()*dy);
    }

    private Edge edge(Point a,Point b){
        double length=distance(a,b);
        if(!(length>0))return null;
        double x=(b.x()-a.x())/length,y=(b.y()-a.y())/length;
        // The support of this ellipse in the page normal direction is
        // |det(M)| / |M u| for a unit tangent u in user space.
        double scale=raster.pixelsPerPoint()*determinant/
                Math.hypot(matrix.a()*x+matrix.c()*y,matrix.b()*x+matrix.d()*y);
        double radius=Math.max(1,Math.floor(drawing.lineWidth()*scale+.5))/(2*scale);
        if(!(radius>0)||!Double.isFinite(radius))throw Interpreter.error("undefinedresult: stroke pen");
        return new Edge(a,b,x,y,radius);
    }

    void solid(List<Point> points,boolean closed){
        int n=points.size();
        var first=vertex(points,0,closed);
        Point start=first;
        Edge previous=null,head=null;
        for(int i=1;i<(closed?n+1:n);i++){
            tick.run();
            Point end=i==n?first:vertex(points,i,closed);
            var line=edge(start,end);
            start=end;
            if(line==null)continue;
            if(previous==null)head=line;
            else join(previous,line);
            emit.accept(List.of(line.offset(line.a,1),line.offset(line.b,1),line.offset(line.b,-1),line.offset(line.a,-1)));
            previous=line;
        }
        if(head==null)return;
        if(closed)join(previous,head);
        else{cap(head,-1);cap(previous,1);}
    }

    private void cap(Edge edge,int direction){
        Point center=direction>0?edge.b:edge.a;
        if(drawing.lineCap()==1){
            arc(center,edge.y*direction,-edge.x*direction,Math.PI,edge.radius,edge.radius);
        }else if(drawing.lineCap()==2){
            Point tip=move(center,edge.x,edge.y,direction*edge.radius);
            emit.accept(List.of(edge.offset(center,1),edge.offset(tip,1),edge.offset(tip,-1),edge.offset(center,-1)));
        }
    }

    private void join(Edge left,Edge right){
        Point center=left.b;
        double cross=left.x*right.y-left.y*right.x,dot=left.x*right.x+left.y*right.y;
        double side=Math.copySign(1,cross);
        if(drawing.lineJoin()==1){
            if(Math.abs(cross)>1e-14||dot<0)
                arc(center,side*left.y,-side*left.x,Math.atan2(cross,dot),left.radius,right.radius);
            return;
        }
        if(Math.abs(cross)<1e-14)return;
        Point a=left.offset(center,side),b=right.offset(center,side);
        if(drawing.lineJoin()==0){
            double t=((b.x()-a.x())*right.y-(b.y()-a.y())*right.x)/cross;
            Point m=move(a,left.x,left.y,t);
            double u=(m.x()-b.x())*right.x+(m.y()-b.y())*right.y;
            if(t>=0&&u<=0&&distance(m,center)<=drawing.miterLimit()*Math.max(left.radius,right.radius)){
                emit.accept(List.of(center,a,m,b));
                return;
            }
        }
        emit.accept(List.of(center,a,b));
    }

    private void arc(Point center,double x,double y,double turn,double from,double to){
        double size=Math.max(from,to)*raster.pixelsPerPoint()*
                (Math.hypot(matrix.a(),matrix.b())+Math.hypot(matrix.c(),matrix.d()));
        int steps=(int)Math.max(2,Math.ceil(Math.abs(turn)/Math.sqrt(.5/size)));
        if(steps>256)throw Interpreter.error("limitcheck: device stroke arc");
        double initial=Math.atan2(y,x);
        var fan=new ArrayList<Point>(steps+2);
        fan.add(center);
        for(int i=0;i<=steps;i++){
            tick.run();
            double fraction=(double)i/steps,angle=initial+turn*fraction;
            fan.add(move(center,Math.cos(angle),Math.sin(angle),from+(to-from)*fraction));
        }
        emit.accept(fan);
    }
}
