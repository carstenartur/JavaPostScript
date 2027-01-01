package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.*;
import java.util.Objects;

// SVG 1.1 (Second Edition) §§7–8 and 11 define transforms, paths and painting.
/** SVG adapter for fills and invertible affine strokes. */
public final class SvgRenderer implements PageRenderer<String> {
    // Signed zero has no geometric effect but differs in JS and Wasm serialization.
    private static double coordinate(double value){return value==0 ? 0.0 : value;}
    private static StringBuilder appendMatrix(StringBuilder out,Matrix m){
        return out.append(coordinate(m.a())).append(' ').append(coordinate(m.b())).append(' ')
                .append(coordinate(m.c())).append(' ').append(coordinate(m.d())).append(' ').append(coordinate(m.e())).append(' ').append(coordinate(m.f()));
    }
    // Placement is serialized separately. Only the bitmap and paint determine the PNG.
    private static final class GlyphImages {
        private record Entry(Color color,String data){}
        private final java.util.IdentityHashMap<Object,Entry> images=new java.util.IdentityHashMap<>();
        private int remaining=1048576;
        String encode(Drawing drawing){
            Object key=drawing.raster().glyphPrototype();
            if(key!=null){
                var entry=images.get(key);
                if(entry!=null&&entry.color().equals(drawing.color()))return entry.data();
            }
            String data=java.util.Base64.getEncoder().encodeToString(RasterPng.encode(drawing));
            if(key!=null&&images.size()<1024&&data.length()<=remaining){
                images.put(key,new Entry(drawing.color(),data));
                remaining-=data.length();
            }
            return data;
        }
    }
    @Override public String render(Page page,Viewport v) {
        Objects.requireNonNull(page);
        Objects.requireNonNull(v);
        var images=new GlyphImages();
        var out=new StringBuilder(128+Math.min(4096,page.drawings().size())*128);
        out.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"");
        out.append("0 0 ").append(v.width()).append(' ').append(v.height()).append("\">");
        out.append("<g transform=\"matrix(1 0 0 -1 ").append(coordinate(-v.x())).append(' ').append(v.y()+v.height()).append(")\">");
        var clips=new java.util.IdentityHashMap<Clip,Integer>();
        Drawing previous=null;
        String style=null;
        int start=0,end=0;
        long shadePixels=0;
        for(var original:page.drawings()) {
            var d=original;
            if(d.shading()!=null){
                double scale=Math.min(2,Math.sqrt(1000000.0/v.width()/v.height()));
                int columns=Math.max(1,(int)Math.min(1000000,Math.ceil(v.width()*scale))),rows=Math.max(1,(int)Math.min(1000000,Math.ceil(v.height()*scale)));
                if((shadePixels+=(long)columns*rows)>8000000)throw new IllegalArgumentException("limitcheck: SVG shading pixels");
                d=Drawing.image(d.shading().raster(v.x(),v.y(),v.width(),v.height(),columns,rows,1004000),d.color(),d.clip());
            }
            int groups=0;
            for(var c=d.clip();c!=null;c=c.parent()) {
                Integer id=clips.get(c);
                if(id==null) {
                    id=clips.size();clips.put(c,id);
                    out.append("<defs><clipPath id=\"clip").append(id).append("\" clipPathUnits=\"userSpaceOnUse\"><path clip-rule=\"")
                        .append(c.evenOdd()?"evenodd":"nonzero").append("\" d=\"");
                    path(out,c.path(),Matrix.identity(),1);
                    out.append("\"/></clipPath></defs>");
                }
                out.append("<g clip-path=\"url(#clip").append(id).append(")\">");groups++;
            }
            if(d.raster()!=null){
                var raster=d.raster();
                var m=raster.imageToPage();
                out.append(raster.interpolate()?"<image image-rendering=\"auto\" width=\"":"<image image-rendering=\"pixelated\" width=\"").append(raster.width()).append("\" height=\"").append(raster.height())
                    .append("\" transform=\"matrix(");
                appendMatrix(out,m)
                    .append(")\" href=\"data:image/png;base64,")
                    .append(images.encode(d)).append("\"/>");
                for(int i=0;i<groups;i++)out.append("</g>");
                continue;
            }
            boolean stroke=d.paint()==Paint.STROKE;
            Matrix m=stroke?d.strokeMatrix():Matrix.identity();
            double det=m.a()*m.d()-m.b()*m.c();
            if(stroke && (!Double.isFinite(det)||det==0))
                throw new IllegalArgumentException("Unsupported singular stroke");
            out.append("<path d=\"");
            path(out,d.path(),m,det);
            out.append('"');
            if(previous!=null&&sameStyle(d,previous)){
                if(style==null)style=out.substring(start,end);
                out.append(style);
            }else{
                start=out.length();
                appendStyle(out,d,m,stroke);
                end=out.length();
                previous=d;
                style=null;
            }
            out.append("/>");
            for(int i=0;i<groups;i++) out.append("</g>");
        }
        return out.append("</g></svg>").toString();
    }
    private static boolean sameStyle(Drawing a,Drawing b){
        if(a.paint()!=b.paint()||!a.color().equals(b.color()))return false;
        return a.paint()!=Paint.STROKE||a.strokeMatrix().equals(b.strokeMatrix())&&StrokeStyle.matches(a,b);
    }
    private static void appendStyle(StringBuilder out,Drawing d,Matrix m,boolean stroke){
        var color=d.color();
        String rgb="rgb("+(color.red()*100)+"%,"+(color.green()*100)+"%,"+(color.blue()*100)+"%)";
        if(stroke) {
            out.append(" fill=\"none\" stroke=\"").append(rgb).append("\" stroke-width=\"").append(d.lineWidth()==0?1:d.lineWidth())
                .append("\" stroke-linecap=\"").append(switch(d.lineCap()){case 1->"round";case 2->"square";default->"butt";})
                .append("\" stroke-linejoin=\"").append(switch(d.lineJoin()){case 1->"round";case 2->"bevel";default->"miter";})
                .append("\" stroke-miterlimit=\"").append(d.miterLimit()).append("\" transform=\"matrix(");
            appendMatrix(out,m).append(")\"");
            if(d.lineWidth()==0)out.append(" vector-effect=\"non-scaling-stroke\"");
            if(!d.dash().isEmpty()) {
                out.append(" stroke-dasharray=\"");
                for(double value:d.dash()) out.append(value).append(' ');
                out.append("\" stroke-dashoffset=\"").append(d.dashOffset()).append('"');
            }
        } else {
            out.append(" fill=\"").append(rgb).append("\" fill-rule=\"")
                .append(d.paint()==Paint.EVEN_ODD_FILL?"evenodd":"nonzero").append('"');
        }
    }
    private static void path(StringBuilder out,java.util.List<Segment> segments,Matrix m,double det) {
        io.github.carstenartur.postscript.GraphicsModel.traverse(segments,new PathSink(){
            public void move(double x,double y){out.append('M');point(out,x,y,m,det);}
            public void line(double x,double y){out.append('L');point(out,x,y,m,det);}
            public void curve(double x1,double y1,double x2,double y2,double x3,double y3){
                out.append('C');point(out,x1,y1,m,det);point(out,x2,y2,m,det);point(out,x3,y3,m,det);
            }
            public void close(){out.append("Z ");}
        });
    }
    private static void point(StringBuilder out,double px,double py,Matrix m,double det) {
        double x=px-m.e(),y=py-m.f();
        double a=(m.d()*x-m.c()*y)/det,b=(-m.b()*x+m.a()*y)/det;
        if(!Double.isFinite(a)||!Double.isFinite(b)) throw new IllegalArgumentException("Invalid transformed point");
        out.append(a).append(' ').append(b).append(' ');
    }
}
