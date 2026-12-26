package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.*;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.image.BufferedImage;

/** Raster adapter with explicit pixel allocation limit. */
public final class Java2DRenderer implements PageRenderer<BufferedImage> {
    private final double pixelsPerPoint;
    private final long maxPixels;
    /** PREVIEW adds sampled small marks and device-positioned glyphs to quarter-pixel strokes. */
    public enum StrokeCoverage { GEOMETRIC, QUARTER_PIXEL, PREVIEW }
    private final StrokeCoverage coverage;
    public Java2DRenderer(double pixelsPerPoint,long maxPixels) {
        this(pixelsPerPoint,maxPixels,StrokeCoverage.GEOMETRIC);
    }
    public Java2DRenderer(double pixelsPerPoint,long maxPixels,StrokeCoverage coverage) {
        this.coverage=java.util.Objects.requireNonNull(coverage);
        if(!Double.isFinite(pixelsPerPoint)||pixelsPerPoint<=0||maxPixels<=0) throw new IllegalArgumentException("Invalid raster limits");
        this.pixelsPerPoint=pixelsPerPoint;this.maxPixels=maxPixels;
    }
    /**
     * Render independent pages concurrently and deliver them in input order on the caller thread.
     * The pixel limit applies per page. At most parallelism images are in flight.
     */
    public void renderPages(Iterable<Page> pages,Viewport viewport,int parallelism,
                            java.util.function.Consumer<BufferedImage> sink)
            throws InterruptedException,java.util.concurrent.ExecutionException {
        if(parallelism<1)throw new IllegalArgumentException("Invalid parallelism");
        java.util.Objects.requireNonNull(sink);
        var pending=new java.util.ArrayDeque<java.util.concurrent.Future<BufferedImage>>();
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(parallelism)){
            try{
                for(Page page:pages){
                    pending.addLast(pool.submit(()->render(page,viewport)));
                    if(pending.size()==parallelism)sink.accept(pending.removeFirst().get());
                }
                while(!pending.isEmpty())sink.accept(pending.removeFirst().get());
            }finally{
                for(var future:pending)future.cancel(true);
            }
        }
    }
    @Override public BufferedImage render(Page page,Viewport v) {
        double w=Math.ceil(v.width()*pixelsPerPoint),h=Math.ceil(v.height()*pixelsPerPoint);
        if(w>Integer.MAX_VALUE||h>Integer.MAX_VALUE||w*h>Math.min(maxPixels,Integer.MAX_VALUE/4)||w<1||h<1)
            throw new IllegalArgumentException("Raster limit");
        var image=new BufferedImage((int)w,(int)h,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.scale(pixelsPerPoint,-pixelsPerPoint);
            g.translate(-v.x(),-v.y()-v.height());
            var edge=coverage==StrokeCoverage.PREVIEW?new BasicStroke((float)(0.25/pixelsPerPoint),0,1):null;
            var originalClip=g.getClip();
            Clip previousClip=null;
            Drawing previousStroke=null;
            BasicStroke stroke=null;
            io.github.carstenartur.postscript.GraphicsModel.Color previousColor=null;
            long shadingPixels=0;
            var path=new Path2D.Double();
            var glyphs=new GlyphMasks();
            // Only supersample compact graphics. Keep work and temporary storage bounded.
            var sampler=edge!=null&&w*h<=65536&&page.drawings().size()<=1024?new ShapeSampler():null;
            for(var d:page.drawings()) {
                if(d.clip()!=previousClip){
                    g.setClip(originalClip);
                    for(var c=d.clip();c!=null;c=c.parent()) g.clip(path(c.path(),c.evenOdd()));
                    previousClip=d.clip();
                }
                if(d.shading()!=null){if((shadingPixels+=(long)image.getWidth()*image.getHeight())>Math.max(maxPixels,8000000L))throw new IllegalArgumentException("limitcheck: shading pixels");drawRaster(g,Drawing.image(d.shading().raster(v.x(),v.y(),v.width(),v.height(),image.getWidth(),image.getHeight(),maxPixels),d.color(),d.clip()));continue;}
                if(d.raster()!=null){drawRaster(g,d);continue;}
                var glyph=d.glyphOutline();
                if(edge!=null&&!glyph.isEmpty()&&glyphs.draw(g,d,glyph))continue;
                if(glyph.isEmpty())append(path,d.path(),d.paint()==Paint.EVEN_ODD_FILL);
                else{
                    append(path,glyph,false);
                    var m=d.strokeMatrix();
                    path.transform(new AffineTransform(m.a(),m.b(),m.c(),m.d(),m.e(),m.f()));
                }
                var c=d.color();
                if(!c.equals(previousColor)){
                    g.setColor(new Color((float)c.red(),(float)c.green(),(float)c.blue()));
                    previousColor=c;
                }
                if(d.paint()==Paint.STROKE) {
                    boolean sampleStroke=sampler!=null&&(d.clip()==null||!d.clip().evenOdd())&&d.dash().isEmpty()&&!hasSlopingEdge(d.path());
                    var m=d.strokeMatrix();
                    var t=new AffineTransform(m.a(),m.b(),m.c(),m.d(),m.e(),m.f());
                    if(d.lineWidth()<0||d.lineWidth()>Float.MAX_VALUE) throw new IllegalArgumentException("Unsupported stroke width");
                    try {
                        boolean identity=t.isIdentity();
                        var local=identity?path:t.createInverse().createTransformedShape(path);
                        if(sampler!=null||previousStroke==null||!sameStroke(previousStroke,d)||coverage!=StrokeCoverage.GEOMETRIC&&!previousStroke.strokeMatrix().equals(m)) {
                        float[] dash=null;float phase=0;
                        if(!d.dash().isEmpty()) {
                            dash=new float[d.dash().size()];double period=0;
                            for(int i=0;i<dash.length;i++) {dash[i]=d.dash().get(i).floatValue();period+=dash[i];}
                            if(dash.length%2!=0) period*=2;
                            phase=(float)(((d.dashOffset()%period)+period)%period);
                        }
                        double width=d.lineWidth();
                        if(coverage!=StrokeCoverage.GEOMETRIC&&width>0&&!sampleStroke){
                            // Conservative coverage of both edges adds one subpixel on average.
                            // The area scale is an approximation for anisotropic transforms.
                            double scale=pixelsPerPoint*Math.sqrt(Math.abs(t.getDeterminant()));
                            if(scale>0&&Double.isFinite(scale))width+=0.25/scale;
                            if(width>Float.MAX_VALUE)throw new IllegalArgumentException("Unsupported stroke width");
                        }
                        stroke=new BasicStroke((float)width,d.lineCap(),d.lineJoin(),(float)Math.min(Float.MAX_VALUE,d.miterLimit()),dash,phase);
                        previousStroke=d;
                        }
                        if(d.lineWidth()==0){
                            var old=g.getTransform();try{g.transform(t);g.setStroke(stroke);g.draw(local);}finally{g.setTransform(old);}
                        }else{
                            var outline=stroke.createStrokedShape(local);
                            var deviceShape=identity?outline:t.createTransformedShape(outline);
                            if(!sampleStroke||!sampler.draw(g,deviceShape,true))g.fill(deviceShape);
                        }
                    } catch(NoninvertibleTransformException e) {throw new IllegalArgumentException("Singular stroke",e);}
                } else {
                    if(edge!=null&&!glyph.isEmpty()){
                        var m=d.strokeMatrix();
                        double x=(m.e()-v.x())*pixelsPerPoint,y=(v.y()+v.height()-m.f())*pixelsPerPoint;
                        path.transform(AffineTransform.getTranslateInstance((Math.floor(x+.5)-x)/pixelsPerPoint,(y-Math.floor(y+.5))/pixelsPerPoint));
                    }
                    if(edge!=null&&!d.textOutline()&&sampler!=null&&sampler.draw(g,path,false))continue;
                    g.fill(path);
                    if(edge!=null&&!d.textOutline()&&hasSlopingEdge(d.path())){
                        // Approximate conservative subpixel coverage only on graphic contours.
                        // Preserve axis-aligned bars, text hinting boundaries and hairline settings.
                        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
                        g.setStroke(edge);
                        g.draw(path);
                        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_DEFAULT);
                    }
                }
            }
        } finally {g.dispose();}
        return image;
    }
    private static boolean fitsTile(java.awt.geom.Rectangle2D bounds,int limit){
        return bounds.getWidth()<=limit&&bounds.getHeight()<=limit
                &&Math.abs(bounds.getX())<1e6&&Math.abs(bounds.getY())<1e6;
    }
    private static final class ShapeSampler {
        private int area,count;
        boolean draw(java.awt.Graphics2D g,java.awt.Shape shape,boolean stroke){
            var old=g.getTransform();
            var bounds=old.createTransformedShape(shape).getBounds2D();
            if(!fitsTile(bounds,256))return false;
            int left=(int)Math.floor(bounds.getX()),top=(int)Math.floor(bounds.getY());
            // A small positive offset disambiguates strokes exactly on sample boundaries.
            double epsilon=stroke?1.0/128:0;
            int w=(int)Math.ceil(bounds.getMaxX()+epsilon)-left,h=(int)Math.ceil(bounds.getMaxY()+epsilon)-top;
            if(w<1||h<1||area+w*h>131072||++count>1024)return false;
            area+=w*h;
            var image=sample(null,shape,old,w,h,epsilon-left,epsilon-top,1,g.getColor().getRGB()&0xffffff);
            blit(g,image,left,top);
            return true;
        }
    }
    // Four samples per axis and 16 output opacity levels. Graphics retain touched
    // subpixels, while text uses a near-half coverage threshold to preserve counters.
    private static BufferedImage sample(BufferedImage scratch,java.awt.Shape shape,AffineTransform transform,int w,int h,
                                        double tx,double ty,int threshold,int rgb){
        var high=scratch!=null?scratch:new BufferedImage(w*4,h*4,BufferedImage.TYPE_INT_ARGB);
        var paint=high.createGraphics();
        try{
            if(scratch!=null){
                paint.setBackground(new Color(0,true));
                paint.clearRect(0,0,w*4,h*4);
            }
            paint.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            paint.scale(4,4);
            paint.translate(tx,ty);
            if(transform!=null)paint.transform(transform);
            paint.fill(shape);
        }finally{paint.dispose();}
        var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        int[] raw=((java.awt.image.DataBufferInt)high.getRaster().getDataBuffer()).getData();
        int[] out=((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData();
        for(int y=0;y<4*h;y++)for(int x=0;x<4*w;x++)
            if((raw[y*high.getWidth()+x]>>>24)>=threshold)out[y/4*w+x/4]++;
        for(int i=0;i<out.length;i++){
            int count=out[i];
            int alpha=Math.min(255,(count>8?count-1:count)*17+(count>=8?1:0));
            out[i]=(alpha<<24)|rgb;
        }
        return image;
    }
    private static void blit(java.awt.Graphics2D g,BufferedImage image,int x,int y){
        var old=g.getTransform();
        try{g.setTransform(new AffineTransform());g.drawImage(image,x,y,null);}
        finally{g.setTransform(old);}
    }
    private static final class GlyphMasks {
        private record Tile(double sx,double sy,int rgb,BufferedImage image,int left,int top){}
        private final java.util.IdentityHashMap<java.util.List<Segment>,Tile> tiles=new java.util.IdentityHashMap<>();
        private int area;
        private BufferedImage scratch;
        boolean draw(java.awt.Graphics2D g,Drawing d,java.util.List<Segment> glyph){
            var m=d.strokeMatrix();
            if(Math.abs(m.b())+Math.abs(m.c())>0)return false;
            var old=g.getTransform();
            double sx=old.getScaleX()*m.a(),sy=old.getScaleY()*m.d();
            double ox=old.getScaleX()*m.e()+old.getTranslateX(),oy=old.getScaleY()*m.f()+old.getTranslateY();
            if(!(Math.abs(ox)<1e8&&Math.abs(oy)<1e8))return false;
            var color=d.color();
            int rgb=new Color((float)color.red(),(float)color.green(),(float)color.blue()).getRGB()&0xffffff;
            var tile=tiles.get(glyph);
            if(tile==null||Double.compare(tile.sx(),sx)!=0||Double.compare(tile.sy(),sy)!=0||tile.rgb()!=rgb){
                var outline=path(glyph,false);
                outline.transform(AffineTransform.getScaleInstance(sx,sy));
                var bounds=outline.getBounds2D();
                if(!fitsTile(bounds,64))return false;
                int left=(int)Math.floor(bounds.getX()),top=(int)Math.floor(bounds.getY());
                int w=(int)Math.ceil(bounds.getMaxX())-left,h=(int)Math.ceil(bounds.getMaxY())-top;
                if(w<1||h<1)return false;
                if(area+w*h>131072||tiles.size()>=1024)return false;
                if(scratch==null||scratch.getWidth()<4*w||scratch.getHeight()<4*h){
                    int width=Math.max(4*w,scratch==null?64:scratch.getWidth());
                    int height=Math.max(4*h,scratch==null?64:scratch.getHeight());
                    scratch=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
                }
                var image=sample(scratch,outline,null,w,h,-left,-top,112,rgb);
                tile=new Tile(sx,sy,rgb,image,left,top);
                area+=w*h;tiles.put(glyph,tile);
            }
            blit(g,tile.image(),(int)Math.floor(ox+0.5)+tile.left(),(int)Math.floor(oy+0.5)+tile.top());
            return true;
        }
    }
    private static boolean hasSlopingEdge(java.util.List<Segment> segments){
        Point last=null;
        for(var segment:segments){
            if(segment instanceof Curve)return true;
            if(segment instanceof Move m)last=m.point();
            else if(segment instanceof Line l){
                var p=l.point();
                if(last!=null&&Double.compare(last.x(),p.x())!=0&&Double.compare(last.y(),p.y())!=0)return true;
                last=p;
            }else last=null;
        }
        return false;
    }
    private void drawRaster(java.awt.Graphics2D g,Drawing drawing){
        var raster=drawing.raster();
        if((long)raster.width()*raster.height()>Math.min(maxPixels,Integer.MAX_VALUE/4))
            throw new IllegalArgumentException("Raster limit");
        var c=drawing.color();
        int maskColor=new Color((float)c.red(),(float)c.green(),(float)c.blue()).getRGB()&0xffffff;
        var m=raster.imageToPage();
        var placement=new AffineTransform(m.a(),m.b(),m.c(),m.d(),m.e(),m.f());
        if(coverage==StrokeCoverage.PREVIEW&&!raster.interpolate()
                &&raster.format()==io.github.carstenartur.postscript.RasterImage.Format.MASK8
                &&drawSmallStencil(g,raster,placement,maskColor))return;
        var image=new BufferedImage(raster.width(),raster.height(),BufferedImage.TYPE_INT_ARGB);
        int[] pixels=((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData();
        raster.copyArgb(pixels,maskColor);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,raster.interpolate()?RenderingHints.VALUE_INTERPOLATION_BILINEAR:RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(image,placement,null);
    }
    // Downsample small axis-aligned bitmap glyphs on a four-by-four device grid.
    // Allocate at output size and preserve the device clip during the blit.
    private boolean drawSmallStencil(java.awt.Graphics2D g,io.github.carstenartur.postscript.RasterImage mask,
                                     AffineTransform placement,int rgb){
        var device=g.getTransform();
        device.concatenate(placement);
        double sx=device.getScaleX(),sy=device.getScaleY(),tx=device.getTranslateX(),ty=device.getTranslateY();
        if(!(sx>0&&sy>0&&sx<=0.5&&sy<=0.5&&Math.abs(tx)<1e8&&Math.abs(ty)<1e8)
                ||Double.compare(Math.abs(device.getShearX()),0)!=0||Double.compare(Math.abs(device.getShearY()),0)!=0)return false;
        int left=(int)Math.floor(tx),top=(int)Math.floor(ty);
        int width=(int)Math.ceil(tx+sx*mask.width())-left,height=(int)Math.ceil(ty+sy*mask.height())-top;
        if(width<1||height<1||(long)width*height>Math.min(4096,maxPixels))return false;
        var image=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
        int[] pixels=((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData();
        int[] columns=new int[width*4];
        for(int i=0;i<columns.length;i++)columns[i]=(int)Math.floor((left-tx+(i+0.5)/4)/sx);
        for(int y=0;y<height*4;y++){
            int row=(int)Math.floor((top-ty+(y+0.5)/4)/sy);
            if(row<0||row>=mask.height())continue;
            for(int x=0;x<columns.length;x++){
                int column=columns[x];
                if(column>=0&&column<mask.width())pixels[(y/4)*width+x/4]+=mask.sample(column,row,0);
            }
        }
        for(int i=0;i<pixels.length;i++)pixels[i]=((pixels[i]+8)/16<<24)|rgb;
        blit(g,image,left,top);
        return true;
    }
    private static boolean sameStroke(Drawing a,Drawing b){
        return Double.compare(a.lineWidth(),b.lineWidth())==0&&a.lineCap()==b.lineCap()&&a.lineJoin()==b.lineJoin()
            &&Double.compare(a.miterLimit(),b.miterLimit())==0&&Double.compare(a.dashOffset(),b.dashOffset())==0&&a.dash().equals(b.dash());
    }
    private static Path2D path(java.util.List<Segment> segments,boolean evenOdd) {
        var path=new Path2D.Double();
        append(path,segments,evenOdd);
        return path;
    }
    // Java2D consumes each path synchronously. Keep clip paths independent.
    private static void append(Path2D.Double path,java.util.List<Segment> segments,boolean evenOdd){
        path.reset();
        path.setWindingRule(evenOdd?Path2D.WIND_EVEN_ODD:Path2D.WIND_NON_ZERO);
        io.github.carstenartur.postscript.GraphicsModel.traverse(segments,new PathSink(){
            public void move(double x,double y){path.moveTo(x,y);}
            public void line(double x,double y){path.lineTo(x,y);}
            public void curve(double x1,double y1,double x2,double y2,double x3,double y3){path.curveTo(x1,y1,x2,y2,x3,y3);}
            public void close(){path.closePath();}
        });
    }
}
