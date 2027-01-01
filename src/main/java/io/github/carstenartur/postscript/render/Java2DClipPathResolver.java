package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.ClipPathResolver;
import io.github.carstenartur.postscript.GraphicsModel;
import java.awt.BasicStroke;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;

// PLRM §4.4.2 defines clipping. Java2D supplies the geometric intersection.
public final class Java2DClipPathResolver implements ClipPathResolver {
    private static Path2D.Double path(List<GraphicsModel.Segment> segments,boolean evenOdd){
        var path=new Path2D.Double(evenOdd?Path2D.WIND_EVEN_ODD:Path2D.WIND_NON_ZERO);
        GraphicsModel.traverse(segments,new GraphicsModel.PathSink(){
            public void move(double x,double y){path.moveTo(x,y);}
            public void line(double x,double y){path.lineTo(x,y);}
            public void curve(double a,double b,double c,double d,double x,double y){path.curveTo(a,b,c,d,x,y);}
            public void close(){path.closePath();}
        });return path;
    }
    @Override public List<GraphicsModel.Segment> resolve(GraphicsModel.Clip clip,List<GraphicsModel.Segment> devicePath,int maxSegments){
        int total=devicePath.size();for(var c=clip;c!=null;c=c.parent()){total=Math.addExact(total,c.path().size());if(total>maxSegments)throw new IllegalArgumentException("limitcheck: clip geometry");}
        var area=new Area(path(devicePath,false));
        for(var c=clip;c!=null;c=c.parent())area.intersect(new Area(path(c.path(),c.evenOdd())));
        return segments(area.getPathIterator(null),maxSegments);
    }
    @Override public List<GraphicsModel.Segment> stroke(GraphicsModel.Drawing drawing,int maxSegments){
        if(drawing.lineWidth()==0)return new io.github.carstenartur.postscript.PortablePathResolver().stroke(drawing,maxSegments);
        if(drawing.path().size()>maxSegments||drawing.lineWidth()<0||drawing.lineWidth()>Float.MAX_VALUE)throw new IllegalArgumentException("limitcheck: stroke outline");
        var m=drawing.strokeMatrix();var tx=new AffineTransform(m.a(),m.b(),m.c(),m.d(),m.e(),m.f());
        float[] dash=null;float phase=0;
        if(!drawing.dash().isEmpty()){dash=new float[drawing.dash().size()];double period=0;for(int i=0;i<dash.length;i++){dash[i]=drawing.dash().get(i).floatValue();period+=dash[i];}if(dash.length%2!=0)period*=2;phase=(float)((drawing.dashOffset()%period+period)%period);}
        try{
            var local=tx.createInverse().createTransformedShape(path(drawing.path(),false));
            var stroke=new BasicStroke((float)drawing.lineWidth(),drawing.lineCap(),drawing.lineJoin(),(float)Math.min(Float.MAX_VALUE,drawing.miterLimit()),dash,phase);
            return segments(stroke.createStrokedShape(local).getPathIterator(tx),maxSegments);
        }catch(NoninvertibleTransformException e){throw new IllegalArgumentException("undefinedresult",e);}
    }
    @Override public List<GraphicsModel.Segment> strokeBoundary(GraphicsModel.Drawing drawing,int maxSegments){
        var outline=stroke(drawing,maxSegments);return segments(new Area(path(outline,false)).getPathIterator(null),maxSegments);
    }
    private static List<GraphicsModel.Segment> segments(PathIterator it,int maxSegments){
        var result=new ArrayList<GraphicsModel.Segment>();
        double[] p=new double[6];double x=0,y=0;
        while(!it.isDone()){
            if(result.size()>=maxSegments)throw new IllegalArgumentException("limitcheck: clip geometry");
            switch(it.currentSegment(p)){
                case PathIterator.SEG_MOVETO -> {x=p[0];y=p[1];result.add(new GraphicsModel.Move(new GraphicsModel.Point(x,y)));}
                case PathIterator.SEG_LINETO -> {x=p[0];y=p[1];result.add(new GraphicsModel.Line(new GraphicsModel.Point(x,y)));}
                case PathIterator.SEG_QUADTO -> {
                    double a=p[0],b=p[1],u=p[2],v=p[3];
                    result.add(new GraphicsModel.Curve(new GraphicsModel.Point(x+2*(a-x)/3,y+2*(b-y)/3),new GraphicsModel.Point(u+2*(a-u)/3,v+2*(b-v)/3),new GraphicsModel.Point(u,v)));x=u;y=v;
                }
                case PathIterator.SEG_CUBICTO -> {x=p[4];y=p[5];result.add(new GraphicsModel.Curve(new GraphicsModel.Point(p[0],p[1]),new GraphicsModel.Point(p[2],p[3]),new GraphicsModel.Point(x,y)));}
                case PathIterator.SEG_CLOSE -> result.add(new GraphicsModel.Close());
                default -> throw new IllegalArgumentException("invalid clip path");
            }
            it.next();
        }
        return List.copyOf(result);
    }
}
