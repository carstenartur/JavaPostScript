package io.github.carstenartur.postscript.render;

import io.github.carstenartur.document.Page;
import io.github.carstenartur.postscript.GraphicsModel;
import io.github.carstenartur.postscript.ContinuousShading;
import io.github.carstenartur.postscript.GraphicsModel.Matrix;
import java.io.IOException;
import java.util.List;
import io.github.carstenartur.document.structure.Structure;

// PLRM §§4.4–4.5 and 4.8 define the path, color and painting operations adapted here.
/** Portable vector page. Reject marks that would require native print capabilities. */
public record PostScriptPage(GraphicsModel.Page model, double width, double height, Structure structure)
        implements Page {
    public PostScriptPage(GraphicsModel.Page model,double width,double height) {
        this(model,width,height,Structure.NONE);
    }
    public PostScriptPage { java.util.Objects.requireNonNull(structure); }
    private static Shape shape(List<GraphicsModel.Segment> path, Matrix m) {
        return pen ->
                GraphicsModel.traverse(
                        path,
                        new GraphicsModel.PathSink() {
                            public void move(double x, double y) {
                                var p = m.apply(x, y);
                                pen.move(p.x(), p.y());
                            }

                            public void line(double x, double y) {
                                var p = m.apply(x, y);
                                pen.line(p.x(), p.y());
                            }

                            public void curve(
                                    double a, double b, double c, double d, double x, double y) {
                                var p = m.apply(a, b);
                                var q = m.apply(c, d);
                                var r = m.apply(x, y);
                                pen.curve(p.x(), p.y(), q.x(), q.y(), r.x(), r.y());
                            }

                            public void close() {
                                pen.close();
                            }
                        });
    }

    private static int channel(double v) {
        return (int) Math.round(v * 255);
    }

    private static Page.Stop stop(double t,List<Double> c) throws IOException {
        if(c.size()!=3)throw new IOException("Expected RGB shading");
        return new Page.Stop(t,c.get(0),c.get(1),c.get(2));
    }

    private static Page.Gradient gradient(ContinuousShading shade) throws IOException {
        var unit=List.of(0.,1.);
        if((shade.type()!=2 && shade.type()!=3) || !shade.colorSpace().equals("DeviceRGB")
                || !unit.equals(shade.domain()) || !(shade.function() instanceof ContinuousShading.Exponential e)
                || e.exponent()!=1 || !unit.equals(e.domain())
                || !(e.range().isEmpty() || e.range().equals(List.of(0.,1.,0.,1.,0.,1.))))
            throw new IOException("Shading requires native output");
        return new Page.Gradient(shade.coords(),List.of(stop(0,e.c0()),stop(1,e.c1())),
                shade.extendStart(),shade.extendEnd());
    }

    // Illustrator-style gradients overpaint the same contour at successive
    // sizes. Centre samples avoid expanding every step onto its neighbour.
    private static boolean ramp(GraphicsModel.Drawing d,List<GraphicsModel.Drawing> drawings,int index){
        if(index<0 || index>=drawings.size())return false;
        var next=drawings.get(index);
        if(next.paint()!=d.paint() || next.clip()!=d.clip() || next.textOutline() ||
                d.path().isEmpty() || d.path().size()!=next.path().size())return false;
        var a=d.color();
        var b=next.color();
        double change=Math.max(Math.abs(a.red()-b.red()),Math.max(Math.abs(a.green()-b.green()),
                Math.abs(a.blue()-b.blue())));
        if(change==0 || change>1.0/16)return false;
        for(int i=0;i<d.path().size();i++)
            if(d.path().get(i).getClass()!=next.path().get(i).getClass())return false;
        return true;
    }

    @Override
    public void replay(Canvas canvas) throws IOException {
        if (canvas.inventory() && model.sides() != GraphicsModel.Sides.UNSPECIFIED)
            canvas.resource("duplex",model.sides().name());
        if (!canvas.inventory() && model.sides() != GraphicsModel.Sides.UNSPECIFIED && canvas.band()==null)
            throw new IOException("Duplex requires native output");
        canvas.transform(1, 0, 0, -1, 0, height);
        GraphicsModel.Clip active=null;
        var drawings=model.drawings();
        for (int i=0;i<drawings.size();i++) {
            var d=drawings.get(i);
            if(d.clip()!=active){
                if(active!=null)canvas.restore();
                active=d.clip();
                if(active!=null)canvas.save();
                for(var clip=active;clip!=null;clip=clip.parent()){
                    if(!canvas.inventory() && clip.stencilTile() && canvas.band()==null)
                        throw new IOException("Stencil clip requires raster output");
                    canvas.clip(shape(clip.path(),Matrix.identity()),clip.evenOdd());
                }
            }
            var box=d.glyphBounds();
            if(box!=null && d.threshold()==null && (d.ink()==null || !d.ink().requiresNativeOutput())
                    && canvas.outsideBand(box.minX(),box.minY(),box.maxX(),box.maxY()))continue;
            canvas.save();
            var threshold=d.threshold();
            var ink=d.ink();
            if (canvas.inventory() && ink!=null && ink.spot()!=null)
                for (String name : ink.spot().names()) canvas.resource("spot",name);
            if(threshold!=null || ink!=null && ink.requiresNativeOutput())
                canvas.printPaint(ink!=null && ink.overprint(),threshold==null?null:
                        new Screen(threshold.width(),threshold.height(),threshold.values()));
            var c = d.color();
            int rgb =
                    0xff000000
                            | channel(c.red()) << 16
                            | channel(c.green()) << 8
                            | channel(c.blue());
            if(d.raster()!=null){
                var r=d.raster();
                samples(canvas,r,rgb,r.interpolate());
            } else if (d.shading()!=null && canvas.inventory()) {
                canvas.shadingResource();
            } else if(d.shading()!=null && canvas.band()!=null){
                var band=canvas.band();
                int cols=band.right()-band.left(),rows=band.end()-band.first();
                if(cols<=0 || rows<=0){
                    canvas.restore();
                    continue;
                }
                double sx=width/band.width(),sy=height/band.height();
                var r=d.shading().raster(band.left()*sx,height-(band.top()+band.end())*sy,
                        cols*sx,rows*sy,cols,rows,4_000_000);
                samples(canvas,r,rgb,false);
            } else if(d.shading()!=null){
                if(!(d.shading() instanceof ContinuousShading shade)) throw new IOException("Mesh requires native output");
                var m=shade.matrix();
                canvas.transform(m.a(),m.b(),m.c(),m.d(),m.e(),m.f());
                canvas.shade(gradient(shade));
            } else if (d.paint() == GraphicsModel.Paint.STROKE) {
                var m = d.strokeMatrix();
                canvas.transform(m.a(), m.b(), m.c(), m.d(), m.e(), m.f());
                canvas.graphic(
                        shape(d.path(), m.inverse()),
                        false,
                        null,
                        rgb,
                        new Stroke(
                                d.lineWidth(),
                                d.lineCap(),
                                d.lineJoin(),
                                d.miterLimit(),
                                d.dash(),
                                d.dashOffset()));
            } else {
                // Traverse shared glyph points directly, without allocating a transformed
                // path segment for each point and each strip.
                var glyph=d.glyphOutline();
                var outline=glyph.isEmpty() ? shape(d.path(),Matrix.identity()) : shape(glyph,d.strokeMatrix());
                boolean evenOdd=d.paint()==GraphicsModel.Paint.EVEN_ODD_FILL;
                if(box!=null && glyph.size()<=128 && box.maxY()-box.minY()<=72)
                    canvas.glyph(outline,evenOdd,rgb);
                else if(d.textOutline() || ramp(d,drawings,i-1) || ramp(d,drawings,i+1))canvas.path(outline,evenOdd,rgb,null,null);
                else canvas.graphic(outline,evenOdd,rgb,null,null);
            }
            canvas.restore();
        }
        if(active!=null)canvas.restore();
    }

    private static void samples(Canvas canvas, io.github.carstenartur.postscript.RasterImage r,
                                int rgb, boolean interpolate) throws IOException {
        var m=r.imageToPage();
        canvas.transform(m.a(),m.b(),m.c(),m.d(),m.e(),m.f());
        canvas.transform(r.width(),0,0,r.height(),0,0);
        canvas.samples(r.width(),r.height(),pixel->r.argb(pixel,rgb),interpolate);
    }
}
