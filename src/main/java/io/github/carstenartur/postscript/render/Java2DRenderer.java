package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.*;
import io.github.carstenartur.postscript.RasterImage;
import io.github.carstenartur.postscript.ContinuousShading;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.image.BufferedImage;

// PLRM §§4.3–4.5 and 7.5 guide path painting and scan conversion onto the host surface.
/** Raster adapter with explicit pixel allocation limit. */
public final class Java2DRenderer implements PageRenderer<BufferedImage> {
    private final double pixelsPerPoint;
    private final long maxPixels;
    private final long shadingBudget;
    /** PREVIEW adds sampled small marks and device-positioned glyphs to quarter-pixel strokes. */
    public enum StrokeCoverage { GEOMETRIC, QUARTER_PIXEL, PREVIEW }
    /** POLYGON opts into approximate preview coverage with Java2D fallback. */
    public enum ScanConversion { JAVA2D, POLYGON }
    private final ScanConversion conversion;
    private final StrokeCoverage coverage;
    public Java2DRenderer(double pixelsPerPoint,long maxPixels) {
        this(pixelsPerPoint,maxPixels,StrokeCoverage.GEOMETRIC);
    }
    public Java2DRenderer(double pixelsPerPoint,long maxPixels,StrokeCoverage coverage) {
        this(pixelsPerPoint,maxPixels,coverage,ScanConversion.JAVA2D);
    }
    public Java2DRenderer(double pixelsPerPoint,long maxPixels,StrokeCoverage coverage,ScanConversion conversion) {
        this(pixelsPerPoint,maxPixels,coverage,conversion,Math.max(maxPixels,8000000L));
    }
    /** Limit cumulative shading grid work separately from the size of one surface. */
    public Java2DRenderer(double pixelsPerPoint,long maxPixels,StrokeCoverage coverage,
                          ScanConversion conversion,long shadingBudget) {
        if(shadingBudget<1)throw new IllegalArgumentException("Invalid shading budget");
        this.shadingBudget=shadingBudget;
        this.conversion=java.util.Objects.requireNonNull(conversion);
        if(conversion==ScanConversion.POLYGON&&coverage!=StrokeCoverage.PREVIEW)
            throw new IllegalArgumentException("Polygon scan conversion requires PREVIEW");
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
    /** Round outward, allowing one unit of floating-point error in preview mode.
     * For example, 120 points at 300 dpi is exactly 500 pixels. */
    public int pixelExtent(double points){
        double value=points*pixelsPerPoint;
        if(!(value>0)||value>Integer.MAX_VALUE)throw new IllegalArgumentException("Raster limit");
        if(coverage==StrokeCoverage.PREVIEW&&value>1)value=Math.nextDown(value);
        return (int)Math.ceil(value);
    }
    @Override public BufferedImage render(Page page,Viewport v) {
        return renderInto(page,v,null);
    }
    /** Reuse a caller-owned ARGB surface after its previous page has been consumed.
     * Passing null allocates a new surface. The returned image is the destination. */
    public BufferedImage renderInto(Page page,Viewport v,BufferedImage destination) {
        int width=pixelExtent(v.width()),height=pixelExtent(v.height());
        return paint(page,v,destination,width,height,(long)width*height,new RasterBuffer());
    }

    /**
     * Create a single-threaded renderer for sequential pages of varying sizes.
     * Each returned image is borrowed until the next render call. Consume it
     * synchronously and never share this renderer across trust boundaries:
     * unused backing storage may still contain pixels from earlier pages.
     * Pages above the retention limit use an independent temporary surface.
     * Drop the renderer after the batch to release its buffer.
     * @param retainedPixels maximum number of ARGB pixels to keep between calls
     * @return an independent batch renderer
     */
    public PageRenderer<BufferedImage> batch(int retainedPixels) {
        if(retainedPixels<1)throw new IllegalArgumentException("Invalid retention limit");
        return new PageRenderer<>(){
            private int[] storage;
            @Override public BufferedImage render(Page page,Viewport v){
                int width=pixelExtent(v.width()),height=pixelExtent(v.height());
                long count=(long)width*height;
                if(count>retainedPixels||count>maxPixels||count>Integer.MAX_VALUE/4)
                    return Java2DRenderer.this.render(page,v);
                if(storage==null||storage.length<count){
                    // Grow only on demand. A new ARGB image is already clear.
                    storage=null;
                    var image=Java2DRenderer.this.render(page,v);
                    storage=((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData();
                    return image;
                }
                var buffer=new java.awt.image.DataBufferInt(storage,(int)count);
                var model=java.awt.image.ColorModel.getRGBdefault();
                var raster=java.awt.image.Raster.createPackedRaster(buffer,width,height,width,
                        new int[]{0xff0000,0xff00,0xff,0xff000000},null);
                var image=new BufferedImage(model,raster,false,null);
                return paint(page,v,image,width,height,count,new RasterBuffer());
            }
        };
    }

    /** Stream headerless RGB rows, top first, composited over white. The caller owns
     * the stream. maxPixels limits each strip, maxPagePixels limits total output.
     * Each strip replays the page. Java2D clipping can change edge antialiasing. */
    public void writeRgb(Page page,Viewport v,int stripRows,long maxPagePixels,java.io.OutputStream out)
            throws java.io.IOException {
        java.util.Objects.requireNonNull(out);
        int width=pixelExtent(v.width()),height=pixelExtent(v.height());
        long pixels=(long)width*height;
        int rows=Math.min(stripRows,height);
        if(rows<1||pixels>maxPagePixels||(long)width*rows>Math.min(maxPixels,Integer.MAX_VALUE/4))
            throw new IllegalArgumentException("Raster limit");
        byte[] row=new byte[3*width];
        var rasters=new RasterBuffer();
        BufferedImage strip=null;
        double top=v.y()+v.height();
        for(int start=0;start<height;start+=rows){
            rows=Math.min(rows,height-start);
            if(strip!=null&&strip.getHeight()!=rows)strip=null;
            // Subtract whole pixel rows before dividing. A rounding change at a
            // half-pixel tie can shift a fitted glyph by an entire device pixel.
            double bottom=coverage==StrokeCoverage.PREVIEW?v.y()+(height-start-rows)/pixelsPerPoint
                    :top-(start+rows)/pixelsPerPoint;
            Viewport part=rows==height?v:new Viewport(v.x(),bottom,
                    v.width(),rows/pixelsPerPoint);
            strip=paint(page,part,strip,width,rows,pixels,rasters);
            writeRows(strip,row,out);
        }
    }

    static final boolean VECTOR_RGB=VectorRgb.AVAILABLE&&ModuleLayer.boot().findModule("jdk.incubator.vector").isPresent()
            &&!Boolean.getBoolean("postscript.scalarRgb");

    static void writeRows(BufferedImage strip,byte[] row,java.io.OutputStream out)
            throws java.io.IOException {
        int width=strip.getWidth();
        // Only our own freshly allocated TYPE_INT_ARGB surfaces have this layout.
        int[] data=((java.awt.image.DataBufferInt)strip.getRaster().getDataBuffer()).getData();
        for(int offset=0;offset<data.length;offset+=width){
            int start=VECTOR_RGB&&width>=32?VectorRgb.convert(data,offset,row):0;
            for(int x=start,i=3*start;x<width;x++){
                int argb=data[offset+x],alpha=argb>>>24;
                if(alpha==0){
                    row[i++]=-1;row[i++]=-1;row[i++]=-1;
                }else if(alpha==255){
                    row[i++]=(byte)(argb>>>16);row[i++]=(byte)(argb>>>8);row[i++]=(byte)argb;
                }else{
                    for(int shift=16;shift>=0;shift-=8)
                        row[i++]=(byte)(255-alpha+(((argb>>>shift)&255)*alpha+127)/255);
                }
            }
            out.write(row);
        }
    }

    private BufferedImage paint(Page page,Viewport v,BufferedImage destination,double w,double h,long pagePixels,RasterBuffer rasters) {
        if(w>Integer.MAX_VALUE||h>Integer.MAX_VALUE||w*h>Math.min(maxPixels,Integer.MAX_VALUE/4)||w<1||h<1)
            throw new IllegalArgumentException("Raster limit");
        if(destination!=null&&(destination.getType()!=BufferedImage.TYPE_INT_ARGB
                ||destination.getWidth()!=(int)w||destination.getHeight()!=(int)h))
            throw new IllegalArgumentException("Expected a matching ARGB surface");
        var image=destination!=null?destination:new BufferedImage((int)w,(int)h,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics();
        java.awt.Graphics2D contour=null;
        try {
            if(destination!=null){
                g.setBackground(new Color(0,true));
                g.clearRect(0,0,(int)w,(int)h);
            }
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.scale(pixelsPerPoint,-pixelsPerPoint);
            double top=v.y()+(coverage==StrokeCoverage.PREVIEW?h/pixelsPerPoint:v.height());
            g.translate(-v.x(),-top);
            var edge=coverage==StrokeCoverage.PREVIEW?new BasicStroke((float)(0.25/pixelsPerPoint),0,1):null;
            var originalClip=g.getClip();
            Clip previousClip=null,scanClip=null;
            ClipWindow rectangles=null;
            var strokes=new StrokePainter();
            io.github.carstenartur.postscript.GraphicsModel.Color previousColor=null;
            long shadingPixels=0;
            var path=new Path2D.Double();
            var scan=conversion==ScanConversion.POLYGON?new PostScriptRasterizer(image,pixelsPerPoint,v.x(),top):null;
            var active=scan;
            var glyphs=new GlyphMasks(page,pagePixels,v.x(),v.y(),pixelsPerPoint);
            var stencils=new Stencils(w,h);
            // Only supersample compact graphics. Keep work and temporary storage bounded.
            // Reserve the extended sampling budget for dense graphics.
            // Text already has its own mask sampler and cache.
            int marks=page.drawings().size();
            boolean dense=edge!=null&&pagePixels<=3000000&&marks>=512&&marks<=24000
                    &&glyphs.textMarks<=marks/4&&glyphs.textMarks<=384
                    &&(marks<=12288||page.drawings().stream().limit(512)
                    .filter(d->!d.path().isEmpty()&&d.path().getLast() instanceof Close).count()>=128);
            boolean compact=pagePixels<=550000||dense&&pagePixels<=256L*page.drawings().size();
            var sampler=edge!=null&&compact&&page.drawings().size()<=24000
                    ?new ShapeSampler((int)w,(int)h,dense,marks<=8&&page.drawings().stream().anyMatch(d->d.paint()!=Paint.STROKE)):null;
            // The sampler charges invisible marks against the page budget.
            // Only cull replays when no sampling decisions depend on them.
            boolean strip=sampler==null&&pagePixels>w*h;
            double bottom=top-h/pixelsPerPoint;
            double guard=2/pixelsPerPoint;
            for(var d:page.drawings()) {
                // Keep the installed Java2D clip separate from the direct writer.
                // A run of clipped vector fills may never need an AWT clip.
                if(scan!=null&&scanClip!=d.clip()){
                    scanClip=d.clip();
                    active=scan.clip(scanClip)?scan:null;
                }
                boolean prepared=active!=null&&sampler==null&&d.shading()==null&&d.raster()==null
                        &&d.paint()!=Paint.STROKE&&!d.textOutline()&&d.glyphOutline().isEmpty();
                if(prepared){
                    append(path,d.path(),d.paint()==Paint.EVEN_ODD_FILL);
                    if(strip&&outside(path,bottom,top,guard))continue;
                    var ink=d.color();
                    if(!ink.equals(previousColor)){
                        g.setColor(new Color((float)ink.red(),(float)ink.green(),(float)ink.blue()));
                        previousColor=ink;
                    }
                    if(active.fill(path,g.getColor().getRGB()))continue;
                }
                if(d.clip()!=previousClip){
                    g.setClip(originalClip);
                    var current=d.clip();
                    if(current!=null&&current.pixelCoverage()){
                        if(rectangles==null)rectangles=new ClipWindow();
                        if(rectangles.installRectangles(g,current,(int)w,(int)h))current=null;
                    }
                    for(var c=current;c!=null;c=c.parent()){
                        var outline=path(c.path(),c.evenOdd());
                        if(c.pixelCoverage())RasterClip.apply(g,outline,(int)w,(int)h);
                        else g.clip(outline);
                    }
                    if(contour!=null){contour.dispose();contour=null;}
                    previousClip=d.clip();
                }
                if(d.shading()!=null){
                    if((shadingPixels+=(long)image.getWidth()*image.getHeight())>shadingBudget)
                        throw new IllegalArgumentException("limitcheck: shading pixels");
                    var raster=shade(d,g,v,image.getWidth(),image.getHeight());
                    drawRaster(rasters,stencils,g,Drawing.image(raster,d.color(),d.clip()));
                    continue;
                }
                if(d.raster()!=null){
                    var raster=d.raster();
                    var m=raster.imageToPage();
                    if(strip&&m.b()==0&&(long)raster.width()*raster.height()<=Math.min(maxPixels,Integer.MAX_VALUE/4)){
                        double end=m.f()+raster.height()*m.d();
                        if(Math.max(m.f(),end)<bottom-guard||Math.min(m.f(),end)>top+guard)continue;
                    }
                    drawRaster(rasters,stencils,g,d);
                    continue;
                }
                var glyph=d.glyphOutline();
                if(edge!=null&&!glyph.isEmpty()&&glyphs.draw(g,d,glyph))continue;
                if(glyph.isEmpty()){if(!prepared)append(path,d.path(),d.paint()==Paint.EVEN_ODD_FILL);}
                else{
                    path.reset();
                    path.setWindingRule(Path2D.WIND_NON_ZERO);
                    path.append(glyphs.source(glyph),false);
                    var m=d.strokeMatrix();
                    path.transform(new AffineTransform(m.a(),m.b(),m.c(),m.d(),m.e(),m.f()));
                }
                var c=d.color();
                if(!c.equals(previousColor)){
                    g.setColor(new Color((float)c.red(),(float)c.green(),(float)c.blue()));
                    previousColor=c;
                }
                var polygon=!d.textOutline()&&glyph.isEmpty()?active:null;
                if(d.paint()==Paint.STROKE) {
                    strokes.draw(d,g,path,polygon,sampler,strip,bottom,top,guard);
                } else {
                    if(edge!=null&&!glyph.isEmpty()){
                        var m=d.strokeMatrix();
                        double x=(m.e()-v.x())*pixelsPerPoint,y=(top-m.f())*pixelsPerPoint;
                        double epsilon=glyphs.roundingEpsilon;
                        path.transform(AffineTransform.getTranslateInstance((Math.floor(x+.5+epsilon)-x)/pixelsPerPoint,(y-Math.floor(y+.5+epsilon))/pixelsPerPoint));
                    }
                    if(strip&&outside(path,bottom,top,guard))continue;
                    if(edge!=null&&!d.textOutline()&&sampler!=null&&sampler.draw(polygon,g,path,false,false,false))continue;
                    g.fill(path);
                    if(edge!=null&&!d.textOutline()&&hasSlopingEdge(d.path())){
                        // Approximate conservative subpixel coverage only on graphic contours.
                        // Preserve axis-aligned bars, text hinting boundaries and hairline settings.
                        if(contour==null){
                            contour=(java.awt.Graphics2D)g.create();
                            contour.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
                            contour.setStroke(edge);
                        }
                        contour.setColor(g.getColor());
                        contour.draw(path);
                    }
                }
            }
        } finally {if(contour!=null)contour.dispose();g.dispose();}
        return image;
    }
    // Keep the stroke pipeline out of the hot page loop. Fill-only pages
    // need neither its compiled branches nor a global stroke cache.
    private final class StrokePainter {
        private Drawing previousStroke;
        private BasicStroke stroke;
        private Matrix matrix;
        private AffineTransform transform,inverseTransform;

        void draw(Drawing d,java.awt.Graphics2D g,Path2D.Double path,PostScriptRasterizer polygon,
                  ShapeSampler sampler,boolean strip,double bottom,double top,double guard){
            boolean sampleStroke=sampler!=null&&(d.clip()==null||!d.clip().evenOdd());
            var m=d.strokeMatrix();
            if(!m.equals(matrix)){
                matrix=m;
                transform=new AffineTransform(m.a(),m.b(),m.c(),m.d(),m.e(),m.f());
                inverseTransform=null;
            }
            var t=transform;
            if(d.lineWidth()<0||d.lineWidth()>Float.MAX_VALUE) throw new IllegalArgumentException("Unsupported stroke width");
            try {
                boolean identity=t.isIdentity();
                // A subpixel-wide line must retain a single sample
                // across its width, even when it straddles two grid cells.
                double scale=pixelsPerPoint*Math.sqrt(Math.abs(t.getDeterminant()));
                double deviceWidth=scale*d.lineWidth();
                boolean aligned=sampleStroke&&!hasSlopingEdge(d.path());
                boolean thin=aligned&&d.lineWidth()>0&&scale>0&&deviceWidth<0.25;
                if(!aligned&&sampleStroke)sampleStroke=(deviceWidth<0.5||d.path().isEmpty()||!(d.path().getLast() instanceof Close))&&sampler.fits(g,path);
                if(sampler!=null||previousStroke==null||!StrokeStyle.matches(previousStroke,d)||coverage!=StrokeCoverage.GEOMETRIC&&!previousStroke.strokeMatrix().equals(m)) {
                    float[] dash=null;float phase=0;
                    if(!d.dash().isEmpty()) {
                        dash=new float[d.dash().size()];double period=0;
                        for(int i=0;i<dash.length;i++) {dash[i]=d.dash().get(i).floatValue();period+=dash[i];}
                        if(dash.length%2!=0) period*=2;
                        phase=(float)(((d.dashOffset()%period)+period)%period);
                    }
                    double width=d.lineWidth();
                    if(sampleStroke&&deviceWidth<0.25&&scale>0)width=Math.min(Float.MAX_VALUE,0.25/scale);
                    else if(aligned&&deviceWidth>=0.25&&deviceWidth<=0.5){
                        width=Math.min(Float.MAX_VALUE,Math.floor(deviceWidth*4+0.5)/(4*scale));
                    }else if(coverage!=StrokeCoverage.GEOMETRIC&&width>0&&!sampleStroke){
                        // Conservative coverage of both edges adds one subpixel on average.
                        // The area scale is an approximation for anisotropic transforms.
                        if(scale>0&&Double.isFinite(scale))width+=0.25/scale;
                        if(width>Float.MAX_VALUE)throw new IllegalArgumentException("Unsupported stroke width");
                    }
                    stroke=new BasicStroke((float)width,d.lineCap(),d.lineJoin(),(float)Math.min(Float.MAX_VALUE,d.miterLimit()),dash,phase);
                    previousStroke=d;
                }
                if(polygon!=null&&sampler==null&&scale>0&&d.lineWidth()>0&&polygon.line(d,stroke,g.getColor().getRGB()))return;
                // This path belongs to the current mark. Keep page coordinates
                // for clipping, hairlines and stencil cells until they are used.
                if(!identity&&inverseTransform==null)inverseTransform=t.createInverse();
                var inverse=inverseTransform;
                if(coverage==StrokeCoverage.PREVIEW&&d.clip()!=null&&d.clip().stencilTile()&&deviceWidth>=1&&d.dash().isEmpty()){
                    // Uncoloured pattern cells have binary coverage. Include both edges.

                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_OFF);
                    g.setStroke(new BasicStroke((float)Math.min(Float.MAX_VALUE,(deviceWidth+1)/pixelsPerPoint),
                            d.lineCap(),d.lineJoin(),stroke.getMiterLimit()));
                    g.draw(path);
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                }else if(d.lineWidth()==0){
                    if(coverage==StrokeCoverage.PREVIEW&&d.dash().isEmpty()&&!path.getBounds2D().isEmpty()){
                        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
                        g.setStroke(new BasicStroke((float)(0.5/pixelsPerPoint),d.lineCap(),d.lineJoin(),stroke.getMiterLimit()));
                        g.draw(path);
                        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_DEFAULT);
                    }else{
                        if(inverse!=null)path.transform(inverse);
                        var old=g.getTransform();try{g.transform(t);g.setStroke(stroke);g.draw(path);}finally{g.setTransform(old);}
                    }
                }else{
                    if(strip&&m.b()==0&&m.c()==0&&Math.abs(m.f())<1e7){
                        // Full width bounds square caps. Include even the longest
                        // permitted miter, after applying the vertical scale.
                        double reach=Math.abs(m.d())*stroke.getLineWidth()*Math.max(1,stroke.getMiterLimit());
                        if(outside(path,bottom,top,guard+reach))return;
                    }
                    if(inverse!=null)path.transform(inverse);
                    java.awt.Shape local=path;
                    if(sampleStroke&&scale>0&&d.path().size()==2&&d.path().getLast() instanceof Curve
                            &&d.lineCap()==BasicStroke.CAP_ROUND&&d.dash().isEmpty()){
                        local=flattenWithTangents(local,scale);
                    }
                    if(sampleStroke&&!aligned&&scale>0&&deviceWidth<0.5&&d.path().size()<=64
                            &&!d.path().isEmpty()&&d.path().getLast() instanceof Close
                            &&sampler.flatten(d,deviceWidth)){
                        // Flatten thin closed curves before offsetting the two edges.
                        var flat=new Path2D.Double();
                        double tolerance=0.5;
                        if(d.path().size()==6&&d.path().get(1) instanceof Curve&&d.path().get(4) instanceof Curve){
                            var bounds=local.getBounds2D();
                            if(Math.max(bounds.getWidth(),bounds.getHeight())*scale<=8)tolerance=0.0625;
                        }
                        flat.append(new java.awt.geom.FlatteningPathIterator(local.getPathIterator(null),tolerance/scale,7),false);
                        local=flat;
                    }
                    var outline=stroke.createStrokedShape(local);
                    if(!identity&&outline instanceof Path2D.Double transformed)transformed.transform(t);
                    else if(!identity)outline=t.createTransformedShape(outline);
                    if(!sampleStroke||!sampler.draw(polygon,g,outline,true,thin,aligned&&deviceWidth>0.5&&d.path().size()<=6&&d.path().size()>=5&&d.path().getLast() instanceof Close))g.fill(outline);
                }
            } catch(NoninvertibleTransformException e) {throw new IllegalArgumentException("Singular stroke",e);}
        }
    }

    private static boolean outside(Path2D.Double path,double bottom,double top,double margin){
        var bounds=path.getBounds2D();
        return bounds.getMaxY()<bottom-margin||bounds.getMinY()>top+margin;
    }
    private RasterImage shade(Drawing d,java.awt.Graphics2D g,Viewport v,int width,int height){
        if(d.shading() instanceof ContinuousShading gradient&&d.clip()!=null){
            var clip=g.getClip();
            if(clip!=null){
                // The shading grid spans the viewport even when its device size
                // rounds up. Include neighbours for rounding and edge coverage.
                var bounds=clip.getBounds2D();
                double sx=width/v.width(),sy=height/v.height();
                double top=v.y()+v.height();
                int x0=(int)Math.clamp(Math.floor((bounds.getMinX()-v.x())*sx)-2,0,width);
                int y0=(int)Math.clamp(Math.floor((top-bounds.getMaxY())*sy)-2,0,height);
                int x1=(int)Math.clamp(Math.ceil((bounds.getMaxX()-v.x())*sx)+2,0,width);
                int y1=(int)Math.clamp(Math.ceil((top-bounds.getMinY())*sy)+2,0,height);
                return gradient.rasterWindow(v.x(),v.y(),v.width(),v.height(),width,height,maxPixels,x0,y0,x1,y1);
            }
        }
        return d.shading().raster(v.x(),v.y(),v.width(),v.height(),width,height,maxPixels);
    }
    // Flatten in device units but retain the end tangents. The first and last
    // chords alone can tilt a cap significantly on a tightly curved stroke.
    private static java.awt.Shape flattenWithTangents(java.awt.Shape shape,double scale){
        var it=shape.getPathIterator(null);
        double[] a=new double[6];
        if(it.currentSegment(a)!=java.awt.geom.PathIterator.SEG_MOVETO)return shape;
        double x=a[0],y=a[1];
        it.next();
        if(it.isDone()||it.currentSegment(a)!=java.awt.geom.PathIterator.SEG_CUBICTO)return shape;
        var flat=new java.awt.geom.FlatteningPathIterator(shape.getPathIterator(null),0.5/scale,6);
        flat.next();
        double[] point=new double[2];
        var result=new Path2D.Double();
        result.moveTo(x,y);
        double lastX=x,lastY=y;
        for(boolean first=true;!flat.isDone();first=false){
            flat.currentSegment(point);
            flat.next();
            if(flat.isDone()){
                if(first)return shape;
                tangent(result,a[4],a[5],a[2],a[3],lastX,lastY,scale);
            }else if(first)tangent(result,x,y,a[0],a[1],point[0],point[1],scale);
            result.lineTo(point[0],point[1]);
            lastX=point[0];lastY=point[1];
        }
        return result;
    }
    private static void tangent(Path2D.Double path,double x,double y,double cx,double cy,double nx,double ny,double scale){
        double dx=cx-x,dy=cy-y,length=Math.hypot(dx,dy);
        if(length==0||dx*(nx-x)+dy*(ny-y)<=0)return;
        double step=Math.min(1/scale,Math.min(length,Math.hypot(nx-x,ny-y)/2));
        path.lineTo(x+dx/length*step,y+dy/length*step);
    }
    private static boolean fitsTile(java.awt.geom.Rectangle2D bounds,int limit){
        return bounds.getWidth()<=limit&&bounds.getHeight()<=limit
                &&Math.abs(bounds.getX())<1e6&&Math.abs(bounds.getY())<1e6;
    }
    private static final class ShapeSampler {
        private final int width,height;
        private final int budget;
        private final boolean dense,icon;

        ShapeSampler(int width,int height,boolean dense,boolean icon){
            this.width=width;
            this.height=height;
            this.dense=dense;
            this.icon=icon;
            budget=dense?4194304:524288;
        }

        boolean flatten(Drawing d,double deviceWidth){
            if(dense)return true;
            var path=d.path();
            int n=path.size();
            if(icon&&n>=6&&path.subList(1,n-1).stream().allMatch(Curve.class::isInstance))return true;
            if(deviceWidth<0.1)return false;
            if(d.lineJoin()==BasicStroke.JOIN_ROUND&&d.lineCap()==BasicStroke.CAP_ROUND)return true;
            // Preserve analytic edges in complex artwork. Flatten simple
            // clipped outlines and short, broad circular markers.
            if(n<6||n>12)return false;
            return d.clip()!=null||n>10&&path.get(1) instanceof Line
                    ||n==6&&path.get(1) instanceof Curve&&path.get(4) instanceof Curve&&deviceWidth>=0.4;
        }

        private int area,count;
        private BufferedImage scratch,output;
        boolean fits(java.awt.Graphics2D g,java.awt.Shape shape){
            var bounds=g.getTransform().createTransformedShape(shape).getBounds2D();
            return fitsTile(bounds,750)&&area+(bounds.getWidth()+6)*(bounds.getHeight()+6)<budget;
        }
        boolean draw(PostScriptRasterizer scan,java.awt.Graphics2D g,java.awt.Shape shape,boolean stroke,boolean thin,boolean rectangle){
            var old=g.getTransform();
            var bounds=old.createTransformedShape(shape).getBounds2D();
            if(!fitsTile(bounds,768))return false;
            int left=(int)Math.floor(bounds.getX()),top=(int)Math.floor(bounds.getY());
            // For rectangular frames wider than the thin-stroke quantization range, break ties towards positive page coordinates.
            // Raster rows run in the opposite direction to page y.
            double epsilon=stroke?1.0/48:0;
            int w=(int)Math.ceil(bounds.getMaxX()+epsilon)-left,h=(int)Math.ceil(bounds.getMaxY()+epsilon)-top;
            if(w<1||h<1||area+w*h>budget||++count>24000)return false;
            area+=w*h;
            // Preserve the sampling budget even for invisible marks. Later marks
            // must make the same coverage choices as a full replay.
            if(left>=width||top>=height||left+w<=0||top+h<=0)return true;
            // Sample large marks in bounded tiles.
            final int tile=64;
            double x=bounds.getCenterX();
            boolean shiftLeft=rectangle&&(x<Math.rint(x)||x>Math.floor(x)&&x-Math.floor(x)<0.5);
            double dx=shiftLeft?-epsilon:epsilon,dy=rectangle?-epsilon:epsilon;
            int rgb=g.getColor().getRGB()&0xffffff;
            if(scan!=null&&!thin&&scan.sampled(shape,dx,dy,rgb|0xff000000))return true;
            if(scratch==null){
                scratch=new BufferedImage(tile*4,tile*4,BufferedImage.TYPE_INT_ARGB);
                output=new BufferedImage(tile,tile,BufferedImage.TYPE_INT_ARGB);
            }
            // Avoid replaying an arbitrarily complex path for each tile.
            if(w>tile||h>tile){
                var segments=shape.getPathIterator(null);
                for(int n=0;n<1024&&!segments.isDone();n++)segments.next();
                if(!segments.isDone()){
                    blit(g,sample(null,null,shape,old,w,h,dx-left,dy-top,thin?128:1,rgb),left,top);
                    return true;
                }
            }
            for(int y=0;y<h;y+=tile){
                for(int col=0;col<w;col+=tile){
                    int tw=Math.min(tile,w-col),th=Math.min(tile,h-y);
                    if(left+col>=width||top+y>=height||left+col+tw<=0||top+y+th<=0)continue;
                    var image=sample(scratch,output,shape,old,tw,th,dx-left-col,dy-top-y,thin?128:1,rgb);
                    blit(g,image,left+col,top+y,tw,th);
                }
            }
            return true;
        }
    }
    // Four samples per axis and 16 output opacity levels. Graphics retain touched
    // subpixels, while text uses a near-half coverage threshold to preserve counters.
    private static BufferedImage sample(BufferedImage scratch,BufferedImage output,java.awt.Shape shape,AffineTransform transform,int w,int h,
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
        var image=output!=null?output:new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        int[] raw=((java.awt.image.DataBufferInt)high.getRaster().getDataBuffer()).getData();
        int[] out=((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData();
        int stride=high.getWidth();
        for(int y=0;y<h;y++){
            for(int x=0;x<w;x++){
                int i=4*(y*stride+x);
                int count=covered(raw,i,threshold)+covered(raw,i+stride,threshold)
                        +covered(raw,i+2*stride,threshold)+covered(raw,i+3*stride,threshold);
                out[y*image.getWidth()+x]=(opacity(count)<<24)|rgb;
            }
        }
        return image;
    }
    // Count one row of a 4x4 sample block. Alpha and threshold are unsigned bytes.
    private static int covered(int[] pixels,int i,int threshold){
        int a=pixels[i],b=pixels[i+1],c=pixels[i+2],d=pixels[i+3];
        if((a|b|c|d)==0)return 0;
        if((a&b&c&d)==-1)return 4;
        return ((a>>>24)>=threshold?1:0)+((b>>>24)>=threshold?1:0)
                +((c>>>24)>=threshold?1:0)+((d>>>24)>=threshold?1:0);
    }
    private static void blit(java.awt.Graphics2D g,BufferedImage image,int x,int y){
        blit(g,image,x,y,image.getWidth(),image.getHeight());
    }
    private static void blit(java.awt.Graphics2D g,BufferedImage image,int x,int y,int w,int h){
        var old=g.getTransform();
        try{
            g.setTransform(new AffineTransform());
            if(w==image.getWidth()&&h==image.getHeight())g.drawImage(image,x,y,null);
            else g.drawImage(image,x,y,x+w,y+h,0,0,w,h,null);
        }
        finally{g.setTransform(old);}
    }
    private static final class GlyphMasks {
        private record Tile(double sx,double sy,int rgb,BufferedImage image,int left,int top){}
        private final java.util.IdentityHashMap<java.util.List<Segment>,Tile> tiles=new java.util.IdentityHashMap<>();
        private final java.util.IdentityHashMap<java.util.List<Segment>,Tile> halfTiles=new java.util.IdentityHashMap<>();
        private int area,segments;
        private final int textMarks;
        private final boolean snapX;
        private final double roundingEpsilon;

        private static boolean onGrid(double x,double y){
            return Math.abs(x*2-Math.rint(x*2))<1e-7&&Math.abs(y*2-Math.rint(y*2))<1e-7;
        }

        GlyphMasks(Page page,long pixels,double left,double bottom,double scale){
            int marks=page.drawings().size();
            int text=0,ties=0,grid=0,turn=0,above=0,yTies=0,below=0;
            // Spend cache space on a second phase when half-pixel origins
            // recur throughout a compact graphic. Bound the preflight pass.
            if(marks<=24000){
                for(var d:page.drawings()){
                    if(d.glyphOutline().isEmpty())continue;
                    text++;
                    double x=(d.strokeMatrix().e()-left)*scale;
                    if(Math.abs(x-Math.floor(x)-.5)<1e-7){
                        ties++;
                        // Use the identical evaluation order as the AWT transform.
                        double deviceX=d.strokeMatrix().e()*scale-left*scale;
                        if(deviceX>Math.floor(x)+.5)above++;
                        if(deviceX<Math.floor(x)+.5)below++;
                    }
                    double y=(d.strokeMatrix().f()-bottom)*scale;
                    if(onGrid(x,y))grid++;
                    if(Math.abs(y-Math.floor(y)-.5)<1e-7)yTies++;
                    if(d.strokeMatrix().b()!=0)turn++;
                }
            }
            textMarks=text;
            // Grid-fitted text keeps one glyph mask per scale. Continuous
            // origins can use a second phase within the same tile budget.
            boolean large=pixels>2000000;
            boolean textGrid=large&&grid*10>=text*9&&turn*2<text&&marks*2<text*3;
            boolean labels=pixels>550000&&grid==text&&marks>text*8&&text<32;
            boolean offGrid=grid*2<text;
            boolean longRun=large&&text>=512&&offGrid
                    ||pixels<=550000&&text>256&&grid==0&&ties*32<text;
            // Keep a consistent bias within a run if floating-point
            // evaluation repeatedly displaces ties to the same side.
            boolean displaced=ties==above&&(large||marks<128)
                    ||large&&ties==below&&ties>=8&&yTies==0
                    ||large&&offGrid&&ties>=16&&above*5>=ties*4&&yTies>0
                    ||pixels>131072&&text<32&&offGrid&&ties<=2&&above>0;
            boolean sparse=(text<=256||yTies>0)&&pixels>550000&&grid>0&&offGrid&&ties>=3&&ties*16<text
                    &&yTies*3<text&&above*4<=ties&&(below>0||yTies>0&&yTies<ties);
            // Sparse labels interleaved with linework often have no
            // common grid. Avoid a second mask for isolated placements.
            boolean isolated=yTies==0&&grid==0&&turn==0&&text>32&&ties<=2&&pixels<=131072;
            boolean linework=large&&yTies==0&&marks>text*16&&offGrid&&ties*4<text;
            boolean rotated=pixels>=8000000&&turn*10>text&&turn*2<text&&text>=64&&ties*8<text&&(grid>0||yTies>0);
            boolean captions=large&&turn>0&&grid==0&&yTies==0&&ties*8<text&&above>0&&below>=above;
            snapX=ties>0&&(textGrid||labels||longRun||displaced||sparse||isolated||linework||rotated||captions);
            boolean pairedAxes=turn*2==text&&offGrid;
            boolean snapY=textGrid&&pixels>=8000000&&ties*3>=text
                    ||longRun&&text>1024||pairedAxes||snapX&&turn>0&&above>0&&large&&ties>=8;
            roundingEpsilon=snapY?0:1e-7;
        }
        private io.github.carstenartur.postscript.GraphicsModel.Color lastPaint;
        private int rgb;
        private BufferedImage scratch;
        private final java.util.IdentityHashMap<java.util.List<Segment>,Path2D.Double> outlines=new java.util.IdentityHashMap<>();
        private record Oversize(double sx,double sy){}
        private final java.util.IdentityHashMap<java.util.List<Segment>,Oversize> rejected=new java.util.IdentityHashMap<>();

        // Cache in glyph space, independent of position, paint and scale.
        // Consumers must transform a copy, never the canonical outline.
        Path2D.Double source(java.util.List<Segment> glyph){
            var outline=outlines.get(glyph);
            if(outline==null){
                outline=new Path2D.Double(Path2D.WIND_NON_ZERO,Math.min(1024,glyph.size()));
                append(outline,glyph,false);
                if(outlines.size()<1024&&glyph.size()<=32768-segments){
                    outlines.put(glyph,outline);
                    segments+=glyph.size();
                }
            }
            return outline;
        }
        boolean draw(java.awt.Graphics2D g,Drawing d,java.util.List<Segment> glyph){
            var m=d.strokeMatrix();
            if(Math.abs(m.b())+Math.abs(m.c())>0)return false;
            var old=g.getTransform();
            double sx=old.getScaleX()*m.a(),sy=old.getScaleY()*m.d();
            double ox=old.getScaleX()*m.e()+old.getTranslateX(),oy=old.getScaleY()*m.f()+old.getTranslateY();
            if(!(Math.abs(ox)<1e8&&Math.abs(oy)<1e8))return false;
            var color=d.color();
            if(!color.equals(lastPaint)){
                rgb=new Color((float)color.red(),(float)color.green(),(float)color.blue()).getRGB()&0xffffff;
                lastPaint=color;
            }
            // Retain the half-pixel phase when a glyph lands exactly between columns.
            boolean half=!snapX&&Math.abs(ox-Math.floor(ox)-0.5)<1e-7;
            var cache=half?halfTiles:tiles;
            var tile=cache.get(glyph);
            if(tile==null||Double.compare(tile.sx(),sx)!=0||Double.compare(tile.sy(),sy)!=0||tile.rgb()!=rgb){
                if(area>=131072||tiles.size()+halfTiles.size()>=1024)return false;
                var miss=rejected.get(glyph);
                if(miss!=null&&Double.compare(miss.sx(),sx)==0&&Double.compare(miss.sy(),sy)==0)return false;
                var outline=new Path2D.Double(source(glyph),new AffineTransform(sx,0,0,sy,half?0.5:0,0));
                var bounds=outline.getBounds2D();
                if(!fitsTile(bounds,64)){
                    if(rejected.size()<1024)rejected.put(glyph,new Oversize(sx,sy));
                    return false;
                }
                int left=(int)Math.floor(bounds.getX()),top=(int)Math.floor(bounds.getY());
                int w=(int)Math.ceil(bounds.getMaxX())-left,h=(int)Math.ceil(bounds.getMaxY())-top;
                if(w<1||h<1)return false;
                if(area+w*h>131072)return false;
                if(scratch==null||scratch.getWidth()<4*w||scratch.getHeight()<4*h){
                    int width=Math.max(4*w,scratch==null?64:scratch.getWidth());
                    int height=Math.max(4*h,scratch==null?64:scratch.getHeight());
                    scratch=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
                }
                var image=sample(scratch,null,outline,null,w,h,-left,-top,112,rgb);
                tile=new Tile(sx,sy,rgb,image,left,top);
                area+=w*h;cache.put(glyph,tile);
            }
            int left=(int)(half?Math.floor(ox):Math.ceil(ox-0.5));
            blit(g,tile.image(),left+tile.left(),(int)Math.floor(oy+0.5+roundingEpsilon)+tile.top());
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
    private void drawRaster(RasterBuffer rasters,Stencils stencils,java.awt.Graphics2D g,Drawing drawing){
        var raster=drawing.raster();
        if((long)raster.width()*raster.height()>Math.min(maxPixels,Integer.MAX_VALUE/4))
            throw new IllegalArgumentException("Raster limit");
        var c=drawing.color();
        int maskColor=raster.format()==RasterImage.Format.MASK8
                ?new Color((float)c.red(),(float)c.green(),(float)c.blue()).getRGB()&0xffffff:0;
        var m=raster.imageToPage();
        var placement=new AffineTransform(m.a(),m.b(),m.c(),m.d(),m.e(),m.f());
        if(coverage==StrokeCoverage.PREVIEW&&!raster.interpolate()
                &&raster.format()==io.github.carstenartur.postscript.RasterImage.Format.MASK8
                &&(stencils.draw(g,raster,placement,maskColor)||drawSmallStencil(g,raster,placement,maskColor)))return;
        var image=rasters.expand(raster,maskColor);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,raster.interpolate()?RenderingHints.VALUE_INTERPOLATION_BILINEAR:RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        // Resolve exact source pixel boundaries towards the next sample for axis-aligned images.
        if(coverage==StrokeCoverage.PREVIEW&&!raster.interpolate()
                &&(raster.format()==RasterImage.Format.RGB8||raster.format()==RasterImage.Format.GRAY8)
                &&m.a()>0&&m.d()<0&&m.a()*pixelsPerPoint<16&&-m.d()*pixelsPerPoint<16&&m.b()==0&&m.c()==0)placement.translate(-1e-6,-1e-6);
        g.drawImage(image,placement,null);
    }
    // A render call owns the buffer, including all its strip replays. ARGB
    // preserves Java2D's sampling rules even when the input is opaque.
    private static final class RasterBuffer {
        private BufferedImage expansion;
        private RasterImage last;
        private int lastColor;

        BufferedImage expand(RasterImage raster,int maskColor){
            if(last==raster&&lastColor==maskColor)return expansion;
            int w=raster.width(),h=raster.height();
            var image=expansion;
            if(image==null||image.getWidth()!=w||image.getHeight()!=h)
                image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            int[] pixels=((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData();
            if(VECTOR_RGB&&pixels.length>=256&&(raster.format()==RasterImage.Format.RGB8||raster.format()==RasterImage.Format.RGBA8))
                VectorRgb.expand(raster.sampleView(),raster.format().components(),pixels);
            else raster.copyArgb(pixels,maskColor);
            if((long)w*h<=1048576){
                expansion=image;
                last=raster;
                lastColor=maskColor;
            }
            return image;
        }
    }

    // Cache one coverage tile per glyph, horizontal phase and paint on this page.
    private final class Stencils {
        private final double width,height;
        Stencils(double width,double height){this.width=width;this.height=height;}
        private record Key(Object source,int phase,int rgb){}
        private record Tile(BufferedImage image,int left,int top){}
        private final java.util.Map<Key,Tile> tiles=new java.util.HashMap<>();
        private int area;
        boolean draw(java.awt.Graphics2D g,RasterImage mask,AffineTransform placement,int rgb){
            var origin=mask.glyphOrigin();
            if(origin==null)return false;
            var t=g.getTransform();
            double x=t.getScaleX()*origin.x()+t.getTranslateX(),y=t.getScaleY()*origin.y()+t.getTranslateY();
            t.concatenate(placement);
            double sx=t.getScaleX(),sy=t.getScaleY();
            if(!(sx>0&&sy>0&&sx<=2.01&&sy<=2.01&&Math.abs(x)<1e8&&Math.abs(y)<1e8)
                    ||Math.abs(t.getShearX())+Math.abs(t.getShearY())>0)return false;
            // Skip wholly invisible glyphs before allocating any coverage tile.
            double u=t.getTranslateX(),v=t.getTranslateY();
            if(u>width+2||v>height+2||u+sx*mask.width()<-2||v+sy*mask.height()<-2)return true;
            int quarter=(int)Math.round(x*4),baseX=quarter>>2;
            // Do not let round-off in a two-to-one reduction flip the baseline.
            int baseY=(int)Math.floor(y+0.5+(Math.abs(sy-0.5)<1e-8?1e-7:0));
            var key=new Key(mask.glyphPrototype(),quarter&3,rgb);
            var tile=tiles.get(key);
            if(tile==null){
                double tx=t.getTranslateX()-x+key.phase()*0.25,ty=t.getTranslateY()-y;
                if(!(Math.abs(tx)<1e8&&Math.abs(ty)<1e8))return false;
                int left=(int)Math.floor(tx-sx/2),top=(int)Math.floor(ty-sy/2);
                int w=(int)Math.ceil(tx+sx*(mask.width()+0.5))-left,h=(int)Math.ceil(ty+sy*(mask.height()+0.5))-top;
                if(w<1||h<1||(long)w*h>Math.min(65536,maxPixels))return false;
                var image=bitmap(mask,sx,sy,tx-left,ty-top,w,h,rgb);
                tile=new Tile(image,left,top);
                if(tiles.size()<2048&&area+w*h<=131072){tiles.put(key,tile);area+=w*h;}
            }
            blit(g,tile.image(),baseX+tile.left(),baseY+tile.top());
            return true;
        }
    }
    // Preserve thin marks by including both neighbouring source pixel centres.
    private static BufferedImage bitmap(RasterImage mask,double sx,double sy,double tx,double ty,int w,int h,int rgb){
        var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        int[] pixels=((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData();
        int[] columns=new int[8*w];
        double dx=extent(sx),dy=extent(sy);
        for(int x=0;x<4*w;x++){
            double centre=(x+0.5)/4-tx;
            columns[2*x]=Math.max(0,(int)Math.floor((centre-dx)/sx));
            columns[2*x+1]=Math.min(mask.width()-1,(int)Math.floor((centre+dx)/sx));
        }
        for(int y=0;y<4*h;y++){
            double centre=(y+0.5)/4-ty;
            int c=Math.max(0,(int)Math.floor((centre-dy)/sy));
            int d=Math.min(mask.height()-1,(int)Math.floor((centre+dy)/sy));
            if(c>d)continue;
            for(int x=0;x<4*w;x++){
                int a=columns[2*x],b=columns[2*x+1];
                if(a>b)continue;
                if(mask.sample(a,c,0)!=0||b!=a&&mask.sample(b,c,0)!=0||
                        c!=d&&(mask.sample(a,d,0)!=0||a!=b&&mask.sample(b,d,0)!=0))
                    pixels[y/4*w+x/4]++;
            }
        }
        // At exactly two source samples per destination pixel the four
        // quadrants have exact area weights, including half coverage (128).
        boolean exact=Math.abs(sx-0.5)<1e-8&&Math.abs(sy-0.5)<1e-8;
        for(int i=0;i<pixels.length;i++){
            int alpha=exact?(pixels[i]*255+8)/16:opacity(pixels[i]);
            pixels[i]=(alpha<<24)|rgb;
        }
        return image;
    }
    private static double extent(double scale){
        // Near a two-to-one reduction the source grid can miss an entire
        // subpixel. Expand by one quarter of a sample except at exact alignment.
        if(scale>0.25&&scale<0.5-1e-8)return 0.0625;
        return scale<=0.25?Math.min(scale/2,0.25-scale):scale>0.5&&scale<=1.01?0.125:0;
    }
    static int opacity(int count){
        return PostScriptRasterizer.opacity(count);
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
