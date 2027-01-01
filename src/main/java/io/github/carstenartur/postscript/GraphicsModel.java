package io.github.carstenartur.postscript;

import java.util.List;

/**
 * Device-independent drawing operations in PostScript page coordinates.
 *
 * PLRM §§4.1–4.4 describe the imaging model, affine matrix order and path segments. Retained
 * drawings capture that state for replay by multiple renderers.
 */
public final class GraphicsModel {
    private GraphicsModel() {}
    public record Point(double x,double y) {}
    static double cross(Point a,Point b,Point p){return (b.x()-a.x())*(p.y()-a.y())-(b.y()-a.y())*(p.x()-a.x());}
    public record Color(double red,double green,double blue) {
        /** Unprofiled DeviceCMYK fallback; not a color-managed conversion. */
        // PLRM §7.2.4 adds black to each subtractive component before complementing it.
        public static Color fromCmyk(double c,double m,double y,double k){
            return new Color(1-Math.min(1,c+k),1-Math.min(1,m+k),1-Math.min(1,y+k));
        }
    }
    public record Matrix(double a,double b,double c,double d,double e,double f) {
        public static Matrix identity() { return new Matrix(1,0,0,1,0,0); }
        public Point apply(double x,double y) { return new Point(a*x+c*y+e,b*x+d*y+f); }
        /** Inverse affine transform. A singular transform raises PostScript undefinedresult. */
        public Matrix inverse(){
            double det=a*d-b*c;
            if(det==0||!Double.isFinite(det))throw new IllegalArgumentException("undefinedresult");
            return new Matrix(d/det,-b/det,-c/det,a/det,(c*f-d*e)/det,(b*e-a*f)/det);
        }
        // PLRM §4.3.3. Transform a point by m first, then by the current matrix.
        public Matrix concat(Matrix m) {
            return new Matrix(a*m.a+c*m.b,b*m.a+d*m.b,a*m.c+c*m.d,b*m.c+d*m.d,
                a*m.e+c*m.f+e,b*m.e+d*m.f+f);
        }
    }
    public sealed interface Segment permits Move,Line,Curve,Close {}
    public record Move(Point point) implements Segment {}
    public record Line(Point point) implements Segment {}
    public record Curve(Point first,Point second,Point end) implements Segment {}
    public record Close() implements Segment {}
    public interface PathSink {
        void move(double x,double y);
        void line(double x,double y);
        void curve(double x1,double y1,double x2,double y2,double x3,double y3);
        void close();
    }
    public static void traverse(List<Segment> path,PathSink sink){
        if(path instanceof TextPath text&&text.placement==null)path=text.data;
        if(path instanceof PackedPath packed){packed.traverse(sink);return;}
        for(Segment segment:path)switch(segment){
            case Move m -> sink.move(m.point().x(),m.point().y());
            case Line l -> sink.line(l.point().x(),l.point().y());
            case Curve c -> sink.curve(c.first().x(),c.first().y(),c.second().x(),c.second().y(),c.end().x(),c.end().y());
            case Close ignored -> sink.close();
        }
    }
    public enum Paint { STROKE,FILL,EVEN_ODD_FILL }
    /** Control box in page coordinates for a placed, filled glyph. */
    public record GlyphBounds(double minX,double minY,double maxX,double maxY) {}
    /** Preserve the distinction between text and graphics for scan conversion. */
    static final class TextPath extends java.util.AbstractList<Segment> implements java.util.RandomAccess {
        private final List<Segment> data;
        private final Matrix placement;
        private final GlyphBounds bounds;
        TextPath(List<Segment> segments){data=immutablePath(segments);placement=null;bounds=null;}
        TextPath(List<Segment> glyph,Matrix transform){this(glyph,transform,null);}
        TextPath(List<Segment> glyph,Matrix transform,GlyphBounds box){
            data=List.copyOf(glyph);placement=transform;bounds=box;
        }
        @Override public int size(){return data.size();}
        private Point place(Point p){return placement.apply(p.x(),p.y());}
        @Override public Segment get(int index){
            var segment=data.get(index);
            if(placement==null)return segment;
            return switch(segment){
                case Move m -> new Move(place(m.point()));
                case Line l -> new Line(place(l.point()));
                case Curve c -> new Curve(place(c.first()),place(c.second()),place(c.end()));
                case Close ignored -> segment;
            };
        }
    }
    private static List<Segment> readPath(List<Segment> path){
        return path instanceof PackedPath||path instanceof TextPath ? path : List.copyOf(path);
    }
    private static List<Segment> immutablePath(List<Segment> path){
        if(path instanceof PackedPath||path instanceof TextPath)return path;
        return Boolean.getBoolean("postscript.packedPaths")?new PackedPath(path):List.copyOf(path);
    }
    // Keep the original geometry for clippath and resolution-independent
    // writers. Like TextPath, this tag affects only device rasterization.
    private static final class CoveragePath extends java.util.AbstractList<Segment> implements java.util.RandomAccess {
        private final List<Segment> data;
        CoveragePath(List<Segment> path){data=immutablePath(path);}
        @Override public Segment get(int index){return data.get(index);}
        @Override public int size(){return data.size();}
    }
    public record Clip(List<Segment> path,boolean evenOdd,Clip parent,boolean stencilTile) {
        public Clip(List<Segment> path,boolean evenOdd,Clip parent){this(path,evenOdd,parent,false);}
        static Clip forPainting(List<Segment> path,boolean evenOdd,Clip parent,boolean stencil,LanguageLevel profile){
            return new Clip(profile==LanguageLevel.COMPATIBILITY?path:new CoveragePath(path),evenOdd,parent,stencil);
        }
        /** Rasterize this clip by pixel intersection before combining with its parent. */
        public boolean pixelCoverage(){return path instanceof CoveragePath;}
        @Override public List<Segment> path(){return readPath(path instanceof CoveragePath p?p.data:path);}
        public Clip {if(!(path instanceof CoveragePath))path=immutablePath(path);}
    }
    /** Native process inks and named colorants for vector marks. */
    public record Spot(List<String> names,List<Double> tints,String alternate,CalculatorFunction transform,boolean separation){
        public Spot{names=List.copyOf(names);tints=List.copyOf(tints);}
    }
    public record Ink(double cyan,double magenta,double yellow,double black,boolean mode,boolean overprint,Spot spot){
        // Negative values leave the earlier mark intact. Zero paints paper white.
        public double plateCoverage(String colorant,boolean sampledCmyk){
            if(spot!=null){
                int index=spot.names().indexOf(colorant);
                if(index<0)index=spot.names().indexOf("All");
                if(index>=0)return spot.tints().get(index);
                return overprint()?-1:0;
            }
            double value=switch(colorant){
                case "Cyan"->cyan();
                case "Magenta"->magenta();
                case "Yellow"->yellow();
                case "Black"->black();
                default->overprint()?-1:0;
            };
            return value==0&&overprint()&&mode()&&!sampledCmyk?-1:value;
        }
        public boolean requiresNativeOutput(){return overprint||spot!=null;}
        public Ink(double cyan,double magenta,double yellow,double black,boolean mode){this(cyan,magenta,yellow,black,mode,true,null);}
    }
    /** Screen samples are gray thresholds for explicit language profiles.
     * The original constructors retain the ink-density convention. */
    public record Threshold(int width,int height,String values,java.util.Map<String,Threshold> plates,boolean grayLevels) {
        public Threshold {plates=java.util.Map.copyOf(plates);}
        public Threshold(int width,int height,String values,java.util.Map<String,Threshold> plates){
            this(width,height,values,plates,false);
        }
        static Threshold gray(int width,int height,String values){
            return new Threshold(width,height,values,java.util.Map.of(),true);
        }
        public Threshold(int width,int height,String values){this(width,height,values,java.util.Map.of());}
        public Threshold forPlate(String name){return plates.getOrDefault(name,this);}
    }
    public record Drawing(List<Segment> path,Paint paint,Color color,double lineWidth,Matrix strokeMatrix,double miterLimit,int lineCap,int lineJoin,List<Double> dash,double dashOffset,Clip clip,RasterImage raster,Shading shading,Ink ink,Threshold threshold) {
        public Drawing(List<Segment> path,Paint paint,Color color,double lineWidth,Matrix strokeMatrix,double miterLimit,int lineCap,int lineJoin,List<Double> dash,double dashOffset,Clip clip,RasterImage raster,Shading shading,Ink ink){
            this(path,paint,color,lineWidth,strokeMatrix,miterLimit,lineCap,lineJoin,dash,dashOffset,clip,raster,shading,ink,null);
        }
        Drawing withThreshold(Threshold value){
            return value==null?this:new Drawing(path,paint,color,lineWidth,strokeMatrix,miterLimit,lineCap,lineJoin,dash,dashOffset,clip,raster,shading,ink,value);
        }
        public Drawing(List<Segment> path,Paint paint,Color color,double lineWidth,Matrix strokeMatrix,double miterLimit,int lineCap,int lineJoin,List<Double> dash,double dashOffset,Clip clip,RasterImage raster,Shading shading){this(path,paint,color,lineWidth,strokeMatrix,miterLimit,lineCap,lineJoin,dash,dashOffset,clip,raster,shading,null);}
        public Drawing(List<Segment> path,Paint paint,Color color,double lineWidth,Matrix strokeMatrix,double miterLimit,int lineCap,int lineJoin,List<Double> dash,double dashOffset,Clip clip,RasterImage raster) {
            this(path,paint,color,lineWidth,strokeMatrix,miterLimit,lineCap,lineJoin,dash,dashOffset,clip,raster,null);
        }
        public static Drawing shade(Shading shading,Clip clip){
            return new Drawing(List.of(),Paint.FILL,new Color(0,0,0),1,Matrix.identity(),10,0,0,List.of(),0,clip,null,java.util.Objects.requireNonNull(shading));
        }
        public Drawing(List<Segment> path,Paint paint,Color color,double lineWidth,Matrix strokeMatrix,double miterLimit,int lineCap,int lineJoin,List<Double> dash,double dashOffset,Clip clip) {
            this(path,paint,color,lineWidth,strokeMatrix,miterLimit,lineCap,lineJoin,dash,dashOffset,clip,null);
        }
        public static Drawing image(RasterImage raster,Color color,Clip clip){
            return image(raster,color,clip,null);
        }
        static Drawing image(RasterImage raster,Color color,Clip clip,Ink ink){
            return new Drawing(List.of(),Paint.FILL,color,1,Matrix.identity(),10,0,0,List.of(),0,clip,java.util.Objects.requireNonNull(raster),null,ink);
        }
        public Drawing(List<Segment> path,Paint paint,Color color,double lineWidth,Matrix strokeMatrix,double miterLimit,int lineCap,int lineJoin,List<Double> dash,double dashOffset) {
            this(path,paint,color,lineWidth,strokeMatrix,miterLimit,lineCap,lineJoin,dash,dashOffset,null);
        }
        public Drawing(List<Segment> path,Paint paint,Color color,double lineWidth,Matrix strokeMatrix,double miterLimit,int lineCap,int lineJoin) {
            this(path,paint,color,lineWidth,strokeMatrix,miterLimit,lineCap,lineJoin,List.of(),0);
        }
        public Drawing(List<Segment> path,Paint paint,Color color,double lineWidth,Matrix strokeMatrix,double miterLimit) {
            this(path,paint,color,lineWidth,strokeMatrix,miterLimit,0,0);
        }
        public Drawing(List<Segment> path,Paint paint,Color color,double lineWidth,Matrix strokeMatrix) {
            this(path,paint,color,lineWidth,strokeMatrix,10);
        }
        @Override public List<Segment> path(){return readPath(path);}
        /** Shared immutable glyph path before strokeMatrix placement, if available. */
        public List<Segment> glyphOutline(){
            return path instanceof TextPath text&&text.placement==strokeMatrix?text.data:List.of();
        }
        /** Null for strokes, arbitrary paths and glyphs without a placement box. */
        public GlyphBounds glyphBounds(){
            return paint==Paint.FILL && path instanceof TextPath text ? text.bounds : null;
        }
        public boolean textOutline(){return path instanceof TextPath;}
        public Drawing { path=immutablePath(path);dash=List.copyOf(dash);if(raster!=null&&!path.isEmpty())throw new IllegalArgumentException("Mixed path and raster drawing"); }
    }
    public record PageSize(double width,double height) {
        static final double MAX_POINTS=20000;
        public PageSize {if(!Double.isFinite(width)||!Double.isFinite(height)||width<=0||height<=0||width>MAX_POINTS||height>MAX_POINTS)throw new IllegalArgumentException("rangecheck: page size");}
    }
    public enum Sides { UNSPECIFIED, SIMPLEX, LONG_EDGE, SHORT_EDGE }
    /** Immutable process-plate settings resolved when a zone is submitted. */
    public record TrapChannel(double stepLimit,double scaling) {}
    public record TrapZone(List<Segment> path,boolean enabled,double width,double blackWidth,
                           double blackDensityLimit,double blackColorLimit,TrapChannel defaults,
                           java.util.Map<String,TrapChannel> channels) {
        public TrapZone {path=List.copyOf(path);channels=java.util.Map.copyOf(channels);}
        public TrapChannel channel(String name){return channels.getOrDefault(name,defaults);}
    }
    public record Page(List<Drawing> drawings,PageSize pageSize,Sides sides,List<TrapZone> trapZones) {
        public Page(List<Drawing> drawings,PageSize size,Sides sides){this(drawings,size,sides,List.of());}
        public Page(List<Drawing> drawings,PageSize size){this(drawings,size,Sides.UNSPECIFIED);}
        public Page(List<Drawing> drawings){this(drawings,null);}
        public Page { java.util.Objects.requireNonNull(sides);drawings=List.copyOf(drawings);trapZones=List.copyOf(trapZones); }
    }
}
