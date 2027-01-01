package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsModel.Close;
import io.github.carstenartur.postscript.GraphicsModel.Curve;
import io.github.carstenartur.postscript.GraphicsModel.Line;
import io.github.carstenartur.postscript.GraphicsModel.Move;
import io.github.carstenartur.postscript.GraphicsModel.Point;
import io.github.carstenartur.postscript.GraphicsModel.Segment;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * Parametric outlines for a host-supplied Chameleon master and descriptor.
 * Based on the design model of US 5,664,086, figures 21–29. This normalized
 * API uses 1000 units per em and does not specify the printer's binary format.
 */
public final class ChameleonFont implements FontSetProgram {
    private static final int MAX_AXES=256;
    private static final int MAX_GLYPHS=65535;
    private static final int MAX_POINTS=65536;
    private static final Point ZERO=new Point(0,0);

    /** One displacement vector per local design axis, or none for an unmarked point. */
    public record Control(double x,double y,List<Point> offsets){
        public Control {
            check(offsets.size()<=MAX_AXES);
            offsets=List.copyOf(offsets);
            coordinate(x,y);
            for(Point p:offsets)coordinate(p.x(),p.y());
        }

        private void validate(int axes){
            check(offsets.isEmpty()||offsets.size()==axes);
        }

        private Point delta(List<Integer> map,List<Double> design,Runnable tick){
            double dx=0,dy=0;
            for(int i=0;i<offsets.size();i++){
                tick.run();
                double weight=design.get(map.get(i));
                dx+=weight*offsets.get(i).x();
                dy+=weight*offsets.get(i).y();
            }
            return point(dx,dy);
        }
    }

    public enum Step { LINE,CUBIC }

    /** First point starts a closed contour. Lines consume one point, cubics three. */
    public record Contour(List<Control> points,List<Step> steps){
        public Contour {
            check(!steps.isEmpty()&&steps.size()<MAX_POINTS&&points.size()<=MAX_POINTS);
            points=List.copyOf(points);
            steps=List.copyOf(steps);
            int expected=1;
            for(Step step:steps)expected+=step==Step.LINE?1:3;
            check(points.size()==expected);
        }

        private void append(Point[] p,List<Segment> path){
            path.add(new Move(p[0]));
            int i=1;
            for(Step step:steps){
                if(step==Step.LINE)path.add(new Line(p[i++]));
                else{
                    path.add(new Curve(p[i],p[i+1],p[i+2]));
                    i+=3;
                }
            }
            path.add(new Close());
        }
    }

    /**
     * designMap selects distinct zero-based master axes in local offset order.
     * The origin is subtracted from the outline. The advance is a vector.
     * Unmarked metric points retain their base coordinates.
     */
    public record Shape(List<Integer> designMap,Control origin,Control advance,List<Contour> contours){
        public Shape {
            check(designMap.size()<=MAX_AXES&&contours.size()<=MAX_POINTS/2);
            designMap=List.copyOf(designMap);
            contours=List.copyOf(contours);
            check(new HashSet<>(designMap).size()==designMap.size());
            for(int axis:designMap)check(axis>=0&&axis<MAX_AXES);
            origin.validate(designMap.size());
            advance.validate(designMap.size());
            int count=0;
            for(Contour contour:contours){
                count+=contour.points.size();
                check(count<=MAX_POINTS);
                for(Control p:contour.points)p.validate(designMap.size());
            }
        }
    }

    /** A shape library shared by multiple descriptors. */
    public record Master(String id,int axisCount,List<Shape> shapes){
        public Master {
            check(!id.isEmpty()&&id.length()<=255&&axisCount>=0&&axisCount<=MAX_AXES);
            check(!shapes.isEmpty()&&shapes.size()<=MAX_GLYPHS);
            shapes=List.copyOf(shapes);
            long count=0;
            for(Shape shape:shapes){
                for(int axis:shape.designMap)check(axis<axisCount);
                for(Contour contour:shape.contours){
                    count+=contour.points.size();
                    check(count<=1_000_000);
                }
            }
        }
    }

    /**
     * Maps glyph names to master shape indices. A descriptor can select a
     * different shape or override an individual horizontal advance by name.
     * Unassigned byte codes use .notdef.
     */
    public record Descriptor(String masterId,String fontName,List<Double> design,
                             Map<String,Integer> glyphs,Map<Integer,String> encoding,Map<String,Double> widths){
        public Descriptor {
            check(!masterId.isEmpty()&&masterId.length()<=255&&design.size()<=MAX_AXES);
            check(glyphs.size()<=MAX_GLYPHS&&encoding.size()<=256&&widths.size()<=glyphs.size());
            design=List.copyOf(design);
            glyphs=Map.copyOf(glyphs);
            encoding=Map.copyOf(encoding);
            widths=Map.copyOf(widths);
            name(fontName);
            for(double d:design)check(Double.isFinite(d));
            check(glyphs.containsKey(".notdef")&&glyphs.keySet().containsAll(widths.keySet()));
            for(var entry:glyphs.entrySet()){
                name(entry.getKey());
                check(entry.getValue()>=0&&entry.getValue()<MAX_GLYPHS);
            }
            for(var entry:encoding.entrySet())
                check(entry.getKey()>=0&&entry.getKey()<256&&glyphs.containsKey(entry.getValue()));
            for(double width:widths.values())coordinate(width,0);
        }
    }

    private final Master master;
    private final Descriptor descriptor;
    private final List<String> names;
    private final List<Double> bbox;

    public ChameleonFont(Master master,Descriptor descriptor){
        this(master,descriptor,()->{});
    }

    /** Charge the initial validation and bounds traversal to the calling job. */
    public ChameleonFont(Master master,Descriptor descriptor,Runnable tick){
        check(master.id.equals(descriptor.masterId)&&master.axisCount==descriptor.design.size());
        this.master=master;
        this.descriptor=descriptor;
        var sorted=new ArrayList<String>();
        var seen=new HashSet<Integer>();
        double x0=Double.POSITIVE_INFINITY,y0=x0,x1=-x0,y1=-y0;
        for(var entry:descriptor.glyphs.entrySet()){
            tick.run();
            if(!entry.getKey().equals(".notdef"))sorted.add(entry.getKey());
            int index=entry.getValue();
            check(index<master.shapes.size());
            if(!seen.add(index))continue;
            Shape shape=master.shapes.get(index);
            metric(shape,shape.advance,tick);
            Point origin=metric(shape,shape.origin,tick);
            for(Contour contour:shape.contours){
                for(Point p:position(shape,origin,contour,tick)){
                    x0=Math.min(x0,p.x());y0=Math.min(y0,p.y());
                    x1=Math.max(x1,p.x());y1=Math.max(y1,p.y());
                }
            }
        }
        Collections.sort(sorted);
        sorted.add(0,".notdef");
        names=List.copyOf(sorted);
        bbox=x0>x1?List.of(0d,0d,0d,0d):List.of(x0,y0,x1,y1);
    }

    public Descriptor descriptor(){return descriptor;}
    /** Stable CharStrings indices, independent of the order of the input maps. */
    public List<String> glyphNames(){return names;}
    /** Conservative font bounds including all Bézier control points. */
    public List<Double> bbox(){return bbox;}

    @Override public int fontType(){return 14;}

    @Override public FontMetricsProvider.Glyph glyph(int index,boolean outlines,Runnable tick){
        check(index>=0&&index<names.size());
        tick.run();
        String name=names.get(index);
        Shape shape=master.shapes.get(descriptor.glyphs.get(name));
        Point advance=metric(shape,shape.advance,tick);
        Double width=descriptor.widths.get(name);
        if(width!=null)advance=new Point(width,advance.y());
        if(!outlines)return new FontMetricsProvider.Glyph(advance,List.of());
        Point origin=metric(shape,shape.origin,tick);
        var path=new ArrayList<Segment>();
        for(Contour contour:shape.contours)contour.append(position(shape,origin,contour,tick),path);
        return new FontMetricsProvider.Glyph(advance,path);
    }

    private Point metric(Shape shape,Control p,Runnable tick){
        Point d=p.delta(shape.designMap,descriptor.design,tick);
        return point(p.x+d.x(),p.y+d.y());
    }

    private Point[] position(Shape shape,Point origin,Contour contour,Runnable tick){
        int n=contour.points.size(),first=-1,last=-1;
        Point[] result=new Point[n];
        for(int i=0;i<n;i++){
            tick.run();
            Control p=contour.points.get(i);
            if(p.offsets.isEmpty())continue;
            result[i]=p.delta(shape.designMap,descriptor.design,tick);
            if(first<0)first=i;
            else interpolate(result,last,i);
            last=i;
        }
        if(first>=0)interpolate(result,last,first+n);
        for(int i=0;i<n;i++){
            Control p=contour.points.get(i);
            Point d=result[i]==null?ZERO:result[i];
            result[i]=point(p.x+d.x()-origin.x(),p.y+d.y()-origin.y());
        }
        return result;
    }

    // Our interpolation rule is linear in cyclic control-point order, including
    // off-curve points. One anchor translates the contour. No anchors leave it fixed.
    private static void interpolate(Point[] offsets,int start,int end){
        int n=offsets.length;
        Point a=offsets[start],b=offsets[end%n];
        for(int i=start+1;i<end;i++){
            double t=(double)(i-start)/(end-start);
            offsets[i%n]=new Point(a.x()+t*(b.x()-a.x()),a.y()+t*(b.y()-a.y()));
        }
    }

    private static Point point(double x,double y){
        coordinate(x,y);
        return new Point(x,y);
    }

    private static void coordinate(double x,double y){
        check(Math.abs(x)<=16_777_216&&Math.abs(y)<=16_777_216);
    }

    private static void name(String value){
        check(!value.isEmpty()&&value.length()<=127);
        for(int i=0;i<value.length();i++){
            char ch=value.charAt(i);
            check(ch>32&&ch<127&&"()<>[]{}/%".indexOf(ch)<0);
        }
    }

    private static void check(boolean valid){
        if(!valid)throw new IllegalArgumentException("invalidfont: Chameleon design");
    }
}
