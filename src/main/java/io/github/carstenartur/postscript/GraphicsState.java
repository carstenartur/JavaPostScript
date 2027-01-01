package io.github.carstenartur.postscript;

import java.util.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;

sealed class GraphicsState permits DrawingTrace.Recorder {
    LanguageLevel profile=LanguageLevel.COMPATIBILITY;
    static final class PathLimit extends IllegalArgumentException {
        private static final long serialVersionUID=1L;
        PathLimit(){super("limitcheck");}
    }
    record Saved(Matrix matrix,Color color,Space space,double cyan,double magenta,double yellow,double black,double width,double flatness,double miterLimit,int lineCap,int lineJoin,List<Double> dash,Object dashSource,double dashOffset,Clip clip,PageDevice device,Interpreter.PatternPaint pattern,boolean patternSpace,Space patternBase,List<Segment> path,Point current,Point start,List<ClipSlot> clipSaves,PathBox declaredBounds,PathBox constraint,boolean nullDevice,boolean strokeAdjust,double smoothness,ColorSetup colors,boolean protectedPath,boolean protectedClip) {}
    private record ClipSlot(Clip value,boolean protectedClip){}
    // PLRM §8.2, charpath. Keep the restriction across path transformations,
    // including use of the current path to create a clipping path.
    private boolean protectedPath,protectedClip;
    void checkPathAccess(){if(protectedPath)throw new IllegalArgumentException("invalidaccess");}
    private final Deque<Saved> saved=new ArrayDeque<>();
    private final List<Drawing> drawings=new ArrayList<>();
    private List<Segment> path=new ArrayList<>();
    private final PackedPath.Builder packed=Boolean.getBoolean("postscript.packedPaths")?new PackedPath.Builder():null;
    int pathSize(){return packed==null?path.size():packed.size();}
    void checkPathLimit(int max) {
        if(pathSize()>max)throw new IllegalArgumentException("limitcheck: user path");
    }
    private List<Segment> pathSnapshot(){return packed==null?List.copyOf(path):packed.snapshot();}
    private void clearPath(){if(packed==null){if(path.size()>4096)path=new ArrayList<>();else path.clear();}else packed.clear();}
    private Matrix matrix=Matrix.identity();
    private Color color=new Color(0,0,0);
    enum Space { DeviceGray, DeviceRGB, DeviceCMYK }
    private Space space=Space.DeviceGray;
    private double cyan,magenta,yellow,black;
    private double width=1,flatness=1,miterLimit=10;
    private int lineCap,lineJoin;
    private List<Double> dash=List.of();
    // A drawing captures numeric dash lengths. currentdash returns the source
    // object with its own VM lifetime and access attributes (PLRM §4.2).
    private Object dashSource;
    private double dashOffset;
    private Clip clip;
    private final List<ClipSlot> clipSaves=new ArrayList<>();
    // setbbox binds the path to device axes, including across later CTM changes.
    private record PathBox(double left,double bottom,double right,double top) {
        void includeIn(double[] box) {
            includePage(box,new Point(left,bottom));
            includePage(box,new Point(right,top));
        }
        PathBox union(PathBox other) {
            if(other==null)return this;
            return new PathBox(Math.min(left,other.left),Math.min(bottom,other.bottom),
                    Math.max(right,other.right),Math.max(top,other.top));
        }
        void check(Point p) {
            // Allow rounding at a boundary after an arc or an inverse transform.
            double dx=16*Math.ulp(Math.max(Math.abs(left),Math.abs(right)));
            double dy=16*Math.ulp(Math.max(Math.abs(bottom),Math.abs(top)));
            if(p.x()<left-dx||p.x()>right+dx||p.y()<bottom-dy||p.y()>top+dy)
                throw new IllegalArgumentException("rangecheck");
        }
    }
    // A user path contributes its box to pathbbox without constraining later elements.
    private PathBox declaredBounds,constraint;
    void beginAppend() {
        constraint=null;
    }
    void endAppend(Saved before) {
        constraint=before.constraint();
    }
    private boolean nullDevice,strokeAdjust=true;
    private double smoothness=.02;
    static final class ColorSetup {
        // The query operators return the user's functions, even when the
        // installed halftone supplies overrides at paint time (PLRM §7.3).
        ToneMapping.Transfer requested=ToneMapping.Transfer.identity();
        ToneMapping.Transfer transfer=requested;
        private ToneMapping.ScreenTransfer screenTransfer;

        void transfer(ToneMapping.Transfer value){
            requested=value;
            transfer=screenTransfer==null?value:screenTransfer.apply(value);
        }

        void screenTransfer(ToneMapping.ScreenTransfer value){
            screenTransfer=value;
            transfer(requested);
        }

        ToneMapping black=ToneMapping.zero(),under=ToneMapping.zero();
        boolean overprint,overprintMode;
        record Screen(double frequency,double angle,Interpreter.Procedure spot){}
        List<Screen> screens=List.of();
        Object halftone,rendering,customSpace;
        List<Double> customComponents=List.of();
        Spot spot;ScreenPattern screenPattern;boolean noInk;
        Threshold threshold(){return screenPattern==null?null:screenPattern.resolve();}
        ColorSetup copy(){var c=new ColorSetup();c.requested=requested;c.transfer=transfer;c.screenTransfer=screenTransfer;c.black=black;c.under=under;c.overprint=overprint;c.overprintMode=overprintMode;c.screens=screens;c.halftone=halftone;c.rendering=rendering;c.customSpace=customSpace;c.customComponents=customComponents;c.spot=spot;c.screenPattern=screenPattern;c.noInk=noInk;return c;}
    }
    private ColorSetup colors=new ColorSetup();
    ColorSetup colors(){return colors;}
    Color paintColor(){return colors.transfer.isIdentity()?color:colors.transfer.color(color,space==Space.DeviceGray);}
    private Ink paintInk(){
        if(cmykTransform!=null||colors.screenTransfer==null&&!colors.transfer.isIdentity())return null;
        Ink ink;
        if(colors.spot!=null)ink=new Ink(0,0,0,0,colors.overprintMode,colors.overprint,colors.spot);
        else if(space==Space.DeviceCMYK)ink=new Ink(cyan,magenta,yellow,black,colors.overprintMode,colors.overprint,null);
        else return null;
        return colors.screenTransfer==null?ink:colors.screenTransfer.ink(ink,colors.requested);
    }
    private PageDevice device=PageDevice.DEFAULT;
    PageDevice device(){return device;}
    private Interpreter.PatternPaint pattern;
    private boolean patternSpace;
    private Space patternBase;
    private Interpreter.RasterDevice raster;
    void rasterDevice(Interpreter.RasterDevice value){raster=value;}
    Matrix defaultMatrix(){
        if(nullDevice)return Matrix.identity();
        if(device.installedMatrix()!=null)return device.installedMatrix();
        return raster==null?device.defaultMatrix(1):new Matrix(1,0,0,1,raster.x(),raster.y()).concat(device.defaultMatrix(raster.pixelsPerPoint()));
    }
    boolean hasPageDevice(){return !nullDevice;}
    void pageDevice(PageDevice next){
        device=next;
        resetTrapZones();
        nullDevice=false;
        colors=new ColorSetup();
        strokeAdjust=true;
        flatness=1;
        smoothness=.02;
        clipSaves.clear();
        initGraphics();
    }
    // Zones belong to page output. Graphics saves only retain device defaults.
    private final List<TrapZone> trapZones=new ArrayList<>();
    void addTrapZone(TrapZone zone){
        if(trapZones.size()>=4096)throw new IllegalArgumentException("limitcheck: trapping zones");
        trapZones.add(zone);
    }
    void resetTrapZones(){
        trapZones.clear();
        for(var zone:device.defaultZones()){tick.run();trapZones.add(zone);}
    }
    void installedMatrix(){device=device.withInstallation(matrix,trapZones);}
    boolean patternSpace(){return patternSpace;}
    Space patternBase(){return patternBase;}
    Interpreter.PatternPaint pattern(){return pattern;}
    void setPatternSpace(Space base){clearCustomSpace();wrapPattern(base,null);}
    // PLRM §4.9.2. Preserve the underlying space, logical components and native ink.
    void wrapPattern(Space base,Interpreter.PatternPaint value){patternSpace=true;patternBase=base;pattern=value;}
    void clearPattern(){pattern=null;patternSpace=false;patternBase=null;}
    Clip clip(){return clip;}
    List<Segment> devicePath(){
        if(nullDevice)return List.of(new Move(new Point(0,0)));
        var size=device.physicalPageSize();
        double x=raster==null?0:raster.x(),y=raster==null?0:raster.y();
        double right=raster==null?size.width():x+raster.width()/raster.pixelsPerPoint();
        double top=raster==null?size.height():y+raster.height()/raster.pixelsPerPoint();
        return List.of(new Move(new Point(x,y)),new Line(new Point(right,y)),new Line(new Point(right,top)),new Line(new Point(x,top)),new Close());
    }
    void clipPathOutline(ClipPathResolver resolver,int limit){
        List<Segment> result;
        if(clip==null||nullDevice)result=devicePath();
        else if(resolver!=null){
            for(var c=clip;c!=null;c=c.parent())for(int n=c.path().size();n>0;n--)tick.run();
            result=resolver.resolve(clip,devicePath(),Math.min(limit,4096));
        }else if(clip.parent()==null&&!clip.evenOdd())result=clip.path();
        else throw new IllegalArgumentException("unsupported: clip intersection requires a geometry provider");
        replacePath(result);
        protectedPath=protectedClip;
    }
    double[] clipBounds(){
        var size=device.physicalPageSize();
        double[] box={0,0,size.width(),size.height()};
        for(var c=clip;c!=null;c=c.parent()){
            var b=pageBounds(c.path());
            box[0]=Math.max(box[0],b[0]);box[1]=Math.max(box[1],b[1]);box[2]=Math.min(box[2],b[2]);box[3]=Math.min(box[3],b[3]);
        }
        return box;
    }
    private static double[] emptyBox() {
        return new double[]{Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};
    }
    double[] pageBounds(List<Segment> segments){
        double[] b=emptyBox();
        for(var segment:segments){tick.run();switch(segment){
            case Move m->includePage(b,m.point());
            case Line l->includePage(b,l.point());
            case Curve c->{includePage(b,c.first());includePage(b,c.second());includePage(b,c.end());}
            case Close ignored->{}
        }}
        return b;
    }
    private static void includePage(double[] b,Point p){b[0]=Math.min(b[0],p.x());b[1]=Math.min(b[1],p.y());b[2]=Math.max(b[2],p.x());b[3]=Math.max(b[3],p.y());}
    List<Segment> currentPath(){return pathSnapshot();}
    private Point current,start;
    private final Runnable tick;
    private final CmykColorTransform cmykTransform;
    private final java.util.function.Consumer<Page> pageSink;
    private final List<String> runs=new ArrayList<>();
    private final List<Integer> runStarts=new ArrayList<>();
    private boolean unmapped;
    private int units;
    boolean collectText(){return pageSink instanceof Interpreter.StructuredSink && !unmapped &&
            !nullDevice && !colors.noInk && suppressPaint==0;}
    void unknownText(){unmapped=true;runs.clear();runStarts.clear();}
    void textRun(String value) {
        if(value.isEmpty())return;
        if(runs.size()>=65536 || value.length()>1_000_000-units){unknownText();return;}
        if (pageSink instanceof Interpreter.AnalysisSink sink && sink.locateText()) runStarts.add(drawings.size());
        runs.add(value);
        units+=value.length();
    }
    VirtualPrinter.Job job;
    private int emitted;
    private boolean atPageBoundary;
    private int suppressPaint;
    void beginMeasure(){suppressPaint++;}
    void endMeasure(){suppressPaint--;}
    GraphicsState(Runnable tick) {this(tick,null);}
    GraphicsState(Runnable tick,java.util.function.Consumer<Page> pageSink) {this(tick,pageSink,null);}
    GraphicsState(Runnable tick,java.util.function.Consumer<Page> pageSink,CmykColorTransform cmykTransform) {this.tick=tick;this.pageSink=pageSink;this.cmykTransform=cmykTransform;}
    private final List<Page> pages=new ArrayList<>();
    /** The in-progress page, or the last completed page just after showpage. */
    Page debugPage() {
        return !pages.isEmpty() && drawings.isEmpty() ? pages.getLast()
                : new Page(drawings,device.media()==null?null:device.physicalPageSize(),device.sides(),trapZones);
    }
    Page page() {
        if(pages.size()>1||(!pages.isEmpty()&&!drawings.isEmpty()&&!atPageBoundary)) throw new IllegalArgumentException("multiple pages: use renderPages");
        return pages.isEmpty()?new Page(atPageBoundary?List.of():drawings,device.media()==null?null:device.physicalPageSize(),device.sides(),trapZones):pages.getFirst();
    }
    List<Page> pages() {
        var result=new ArrayList<>(pages);
        if(!atPageBoundary&&(!drawings.isEmpty()||result.isEmpty())) result.add(new Page(drawings,device.media()==null?null:device.physicalPageSize(),device.sides(),trapZones));
        return List.copyOf(result);
    }
    void emitPage(){
        for(int n=drawings.size();n>0;n--)tick.run();
        for(int n=trapZones.size();n>0;n--)tick.run();
        var page=new Page(drawings,device.media()==null?null:device.physicalPageSize(),device.sides(),trapZones);
        if(pageSink instanceof Interpreter.AnalysisSink sink)
            for(int start:runStarts)sink.runStart(start);
        if(pageSink instanceof Interpreter.StructuredSink structured)structured.page(page,List.copyOf(runs));
        else if(pageSink==null)pages.add(page);
        else pageSink.accept(page);
        emitted++;
        if(job!=null)job.emitted(emitted);
    }
    void finishPages(){if(pageSink!=null&&!atPageBoundary&&(!drawings.isEmpty()||emitted==0)){emitPage();drawings.clear();}}
    void emitCopies(int count){for(int i=0;i<count;i++){tick.run();emitPage();}}
    // A deferred image and marks painted by the next BeginPage are still
    // available for painting, but do not by themselves imply an extra page.
    void pageBoundary(){atPageBoundary=true;}
    void deviceActivated(){if(emitted>0)pageBoundary();}
    boolean auditing() { return pageSink instanceof Interpreter.AnalysisSink; }
    Interpreter.AnalysisSink fontSink() {
        return pageSink instanceof Interpreter.AnalysisSink sink && sink.locateText()
                && !nullDevice && !colors.noInk && suppressPaint==0 ? sink : null;
    }
    void resource(String type,String label) {
        if (pageSink instanceof Interpreter.AnalysisSink sink) sink.resource(type,label);
    }
    void erasePage(){
        if (pageSink instanceof Interpreter.AnalysisSink sink) sink.erased();
        drawings.clear();runs.clear();runStarts.clear();units=0;unmapped=false;atPageBoundary=false;}
    void initClip(){
        protectedClip=false;
        clip=!nullDevice&&device.media()==null?null:Clip.forPainting(devicePath(),false,null,false,profile);
    }
    void initGraphics(){
        // PLRM §8.2 preserves the clipping stack and device-dependent state.
        clear();matrix=defaultMatrix();gray(0);width=1;miterLimit=10;
        lineCap=0;lineJoin=0;dash=List.of();dashSource=null;dashOffset=0;initClip();
    }
    static final class Checkpoint {
        private final Saved state;
        private final List<Saved> stack;
        private Checkpoint(Saved state,List<Saved> stack){this.state=state;this.stack=stack;}
        Saved state(){return state;}
    }
    List<Segment> savedPath(){return pathSnapshot();}
    // Tile geometry and clipping belong to the destination, not the prototype.
    Saved patternSnapshot() {
        return new Saved(matrix,color,space,cyan,magenta,yellow,black,width,flatness,miterLimit,lineCap,lineJoin,dash,dashSource,dashOffset,null,device,null,false,null,List.of(),null,null,List.of(),null,null,nullDevice,strokeAdjust,smoothness,colors.copy(),false,false);
    }
    void beginTile(Saved creation,boolean stencil){
        var targetColors=colors;var targetClip=clip;var targetDevice=device;boolean muted=nullDevice,restricted=protectedClip;
        var base=color;var baseSpace=space;double c=cyan,m=magenta,y=yellow,k=black;
        apply(creation);
        clip=targetClip;device=targetDevice;nullDevice=muted;protectedClip=restricted;
        if(stencil){
            colors=targetColors;color=base;space=baseSpace;cyan=c;magenta=m;yellow=y;black=k;
        }
    }
    Saved snapshot() {
        for(int i=0;i<pathSize();i++) tick.run();
        return new Saved(matrix,color,space,cyan,magenta,yellow,black,width,flatness,miterLimit,lineCap,lineJoin,dash,dashSource,dashOffset,clip,device,pattern,patternSpace,patternBase,savedPath(),current,start,List.copyOf(clipSaves),declaredBounds,constraint,nullDevice,strokeAdjust,smoothness,colors.copy(),protectedPath,protectedClip);
    }
    Checkpoint checkpoint() {
        for(int n=saved.size();n>0;n--) tick.run();
        return new Checkpoint(snapshot(),List.copyOf(saved));
    }
    void restoreCheckpoint(Checkpoint checkpoint) {
        saved.clear();saved.addAll(checkpoint.stack);
        apply(checkpoint.state);
    }
    static final class SaveLimit extends IllegalArgumentException {
        private static final long serialVersionUID=1L;
        SaveLimit(){super("limitcheck");}
    }
    void enterSavedState(){clipSaves.clear();}
    void save() {
        if(saved.size()>=128)throw new SaveLimit();
        saved.push(snapshot());
        enterSavedState();
    }
    Saved restoreTarget(boolean all){
        if(saved.isEmpty())throw new IllegalArgumentException("invalidrestore");
        return all?saved.getLast():saved.getFirst();
    }
    void restore() {
        if(saved.isEmpty()) throw new IllegalArgumentException("invalidrestore");
        apply(saved.pop());
    }
    void apply(Saved s) {
        matrix=s.matrix();color=s.color();space=s.space();cyan=s.cyan();magenta=s.magenta();yellow=s.yellow();black=s.black();width=s.width();flatness=s.flatness();miterLimit=s.miterLimit();lineCap=s.lineCap();lineJoin=s.lineJoin();dash=s.dash();dashSource=s.dashSource();dashOffset=s.dashOffset();clip=s.clip();device=s.device();pattern=s.pattern();patternSpace=s.patternSpace();patternBase=s.patternBase();clipSaves.clear();clipSaves.addAll(s.clipSaves());declaredBounds=s.declaredBounds();constraint=s.constraint();nullDevice=s.nullDevice();strokeAdjust=s.strokeAdjust();smoothness=s.smoothness();colors=s.colors().copy();
        protectedPath=s.protectedPath();protectedClip=s.protectedClip();
        if(packed==null)path=new ArrayList<>(s.path());else {packed.clear();GraphicsModel.traverse(s.path(),packed);}current=s.current();start=s.start();
    }
    Matrix matrix() {return matrix;}
    void setMatrix(Matrix value) {matrix=value;}
    void concat(Matrix m) {
        var n=matrix.concat(m);
        if(!Double.isFinite(n.a())||!Double.isFinite(n.b())||!Double.isFinite(n.c())||
           !Double.isFinite(n.d())||!Double.isFinite(n.e())||!Double.isFinite(n.f()))
            throw new IllegalArgumentException("undefinedresult");
        matrix=n;
    }
    Matrix inverseMatrix(){return matrix.inverse();}
    List<Segment> normalizedPath(){return PathOperations.normalize(pathSnapshot(),tick);}
    void appendOutline(List<Segment> outline,Matrix transform,boolean restricted){
        for(var segment:outline){
            tick.run();
            switch(segment){
                case Move m->{var p=transform.apply(m.point().x(),m.point().y());move(p.x(),p.y());}
                case Line l->{var p=transform.apply(l.point().x(),l.point().y());line(p.x(),p.y());}
                case Curve c->{var a=transform.apply(c.first().x(),c.first().y());var b=transform.apply(c.second().x(),c.second().y());var p=transform.apply(c.end().x(),c.end().y());curve(a.x(),a.y(),b.x(),b.y(),p.x(),p.y());}
                case Close ignored->close();
            }
            if(restricted&&!(segment instanceof Move))protectedPath=true;
        }
    }
    void replacePath(List<Segment> replacement){
        declaredBounds=null;constraint=null;clearPath();current=null;start=null;
        for(var segment:replacement){
            tick.run();
            switch(segment){case Move m->{current=m.point();start=current;}case Line l->current=l.point();case Curve c->current=c.end();case Close ignored->current=start;}
        }
        if(packed==null)path=new ArrayList<>(replacement);else GraphicsModel.traverse(replacement,packed);
    }
    private void transformPath(List<Segment> replacement) {
        var box=declaredBounds;
        var limit=constraint;
        replacePath(replacement);
        declaredBounds=box;
        constraint=limit;
    }
    void reversePath(){transformPath(PathOperations.reverse(pathSnapshot(),tick));}
    void flattenPath(){
        var source=pathSnapshot();
        for(var segment:source){
            tick.run();
            if(segment instanceof Curve){
                transformPath(PathOperations.flatten(source,flatness,tick));
                return;
            }
        }
    }
    void flatness(double value){flatness=Math.clamp(value,0.2,100);}
    double flatness(){return flatness;}
    /** PLRM §8.2, arct and arcto. Compute both tangencies in user space. */
    double[] tangentArc(double x1,double y1,double x2,double y2,double radius){
        boolean legacy=profile==LanguageLevel.COMPATIBILITY;
        if(legacy&&radius<0)throw new IllegalArgumentException("rangecheck");
        var origin=currentPoint();
        double ax=x1-origin.x(),ay=y1-origin.y(),bx=x2-x1,by=y2-y1;
        double al=Math.hypot(ax,ay),bl=Math.hypot(bx,by);
        if(!Double.isFinite(al)||!Double.isFinite(bl))throw new IllegalArgumentException("undefinedresult");
        if(al==0||bl==0){
            if(!legacy)throw new IllegalArgumentException("undefinedresult");
            line(x1,y1);return new double[]{x1,y1,x1,y1};
        }
        // Check proportional input vectors before rounding each direction to unit length.
        boolean collinear=Double.compare(ax*by,ay*bx)==0&&Double.isFinite(ax*by)&&ax*by!=0;
        ax/=al;ay/=al;bx/=bl;by/=bl;
        double cross=ax*by-ay*bx,dot=Math.clamp(ax*bx+ay*by,-1,1);
        if(legacy?Math.abs(cross)<1e-14||radius==0:collinear||cross==0){
            line(x1,y1);return new double[]{x1,y1,x1,y1};
        }
        double turn=Math.atan2(cross,dot);
        // Use the half-angle identity with the larger sum. Near a reversal,
        // evaluating tan(turn/2) would lose the small difference from pi.
        double distance=legacy?radius*Math.tan(Math.abs(turn)/2):
                (dot>=0?radius*(Math.abs(cross)/(1+dot)):radius/Math.abs(cross)*(1-dot));
        double tx=x1-ax*distance,ty=y1-ay*distance,ux=x1+bx*distance,uy=y1+by*distance;
        double sign=Math.signum(cross),cx=tx-ay*radius*sign,cy=ty+ax*radius*sign;
        if(legacy){
            double angle=Math.toDegrees(Math.atan2(ty-cy,tx-cx));
            arc(cx,cy,radius,angle,angle+Math.toDegrees(turn),cross<0,Integer.MAX_VALUE);
        }else{
            // The signed radius scales the unit normals, including at zero.
            double from=Math.toDegrees(Math.atan2(-sign*ax,sign*ay));
            double to=Math.toDegrees(Math.atan2(-sign*bx,sign*by));
            appendArc(cx,cy,radius,from,to,Math.toDegrees(turn),new Point(tx,ty),new Point(ux,uy),Integer.MAX_VALUE);
        }
        return new double[]{tx,ty,ux,uy};
    }
    private Point point(double x,double y) {
        return finitePoint(matrix.apply(x,y));
    }
    private static Point finitePoint(Point p) {
        if(!Double.isFinite(p.x())||!Double.isFinite(p.y())) throw new IllegalArgumentException("undefinedresult");
        return p;
    }
    private Point pathPoint(double x,double y) {
        return checked(point(x,y));
    }
    private Point checked(Point p) {
        if(constraint!=null)constraint.check(p);
        return p;
    }
    void move(double x,double y) {moveTo(pathPoint(x,y));}
    private void moveTo(Point end) {
        current=end;start=current;
        // A moveto supersedes an empty subpath, including a previous text advance.
        if(packed!=null)packed.moveTo(current.x(),current.y());
        else if(!path.isEmpty()&&path.getLast() instanceof Move)path.set(path.size()-1,new Move(current));
        else path.add(new Move(current));
    }
    private boolean endsInClose(){
        return packed==null?!path.isEmpty()&&path.getLast() instanceof Close:packed.endsInClose();
    }
    // A segment following closepath starts a fresh subpath at the old origin.
    // Append its implicit moveto only after validating the entire new segment.
    private void startSegment(){
        if(profile!=LanguageLevel.COMPATIBILITY&&endsInClose())moveTo(current);
    }
    void line(double x,double y) {requireCurrent();lineTo(pathPoint(x,y));}
    private void lineTo(Point end) {
        startSegment();current=end;
        if(packed==null)path.add(new Line(current));else packed.line(current.x(),current.y());
    }
    void curve(double x1,double y1,double x2,double y2,double x3,double y3) {
        requireCurrent();curveTo(pathPoint(x1,y1),pathPoint(x2,y2),pathPoint(x3,y3));
    }
    private void curveTo(Point a,Point b,Point end) {
        startSegment();current=end;
        if(packed==null)path.add(new Curve(a,b,current));else packed.curve(a.x(),a.y(),b.x(),b.y(),current.x(),current.y());
    }
    /** PLRM §8.2, pathbbox. The final empty subpath is omitted at LanguageLevel 2 and later. */
    double[] pathBounds() {
        var segments=packed==null?path:packed.snapshot();
        if(profile!=LanguageLevel.LEVEL_1&&segments.size()>1&&segments.getLast() instanceof Move)
            segments=segments.subList(0,segments.size()-1);
        return userBounds(segments,true);
    }
    /** An exported user path must enclose all coordinates, even a final moveto. */
    double[] userPathBounds(List<Segment> segments) {
        return userBounds(segments,false);
    }
    private double[] userBounds(List<Segment> segments,boolean snapToRaster) {
        if(segments.isEmpty()&&declaredBounds==null)throw new IllegalArgumentException("nocurrentpoint");
        double[] deviceBox=pageBounds(segments);
        if(declaredBounds!=null)declaredBounds.includeIn(deviceBox);
        double det=matrix.a()*matrix.d()-matrix.b()*matrix.c();
        if(det==0||!Double.isFinite(det))throw new IllegalArgumentException("undefinedresult");
        if(snapToRaster&&raster!=null){
            double grid=256*raster.pixelsPerPoint();
            for(int i=0;i<deviceBox.length;i++){
                double origin=(i&1)==0?raster.x():raster.y();
                deviceBox[i]=origin+Math.rint((deviceBox[i]-origin)*grid)/grid;
            }
        }
        // Under a shear or rotation, any of the four corners can be an extremum.
        double[] bounds=emptyBox();
        for(int x=0;x<=2;x+=2)for(int y=1;y<=3;y+=2) {
            var corner=new Point(deviceBox[x],deviceBox[y]);
            includePage(bounds,toUserSpace(corner,det));
        }
        return bounds;
    }
    Point currentPoint() {
        requireCurrent();
        double det=matrix.a()*matrix.d()-matrix.b()*matrix.c();
        if(det==0||!Double.isFinite(det)) throw new IllegalArgumentException("undefinedresult");
        return toUserSpace(current,det);
    }
    private Point toUserSpace(Point p,double det){
        double x=p.x()-matrix.e(),y=p.y()-matrix.f();
        double u=(matrix.d()*x-matrix.c()*y)/det,v=(matrix.a()*y-matrix.b()*x)/det;
        if(!Double.isFinite(u)||!Double.isFinite(v)) throw new IllegalArgumentException("undefinedresult");
        return new Point(u,v);
    }
    // Transform distances without the translation or an inverse. This also
    // works when the CTM is singular. Compatibility retains its old rounding.
    private Point offset(double dx,double dy){
        double x=matrix.a()*dx+matrix.c()*dy,y=matrix.b()*dx+matrix.d()*dy;
        return checked(finitePoint(new Point(current.x()+x,current.y()+y)));
    }
    void relativeMove(double x,double y) {
        if(profile==LanguageLevel.COMPATIBILITY){var p=currentPoint();move(p.x()+x,p.y()+y);return;}
        requireCurrent();moveTo(offset(x,y));
    }
    void relativeLine(double x,double y) {
        if(profile==LanguageLevel.COMPATIBILITY){var p=currentPoint();line(p.x()+x,p.y()+y);return;}
        requireCurrent();lineTo(offset(x,y));
    }
    void relativeCurve(double x1,double y1,double x2,double y2,double x3,double y3) {
        if(profile==LanguageLevel.COMPATIBILITY){
            var p=currentPoint();curve(p.x()+x1,p.y()+y1,p.x()+x2,p.y()+y2,p.x()+x3,p.y()+y3);
            return;
        }
        requireCurrent();curveTo(offset(x1,y1),offset(x2,y2),offset(x3,y3));
    }
    void arc(double x,double y,double radius,double from,double to,boolean clockwise,int remaining) {
        boolean legacy=profile==LanguageLevel.COMPATIBILITY;
        if(legacy&&radius<0)throw new IllegalArgumentException("rangecheck");
        double sweep=to-from;
        // Reduce endpoints separately only when wrapping in the other direction.
        if(!legacy&&(clockwise?to>from:to<from))sweep=to%360-from%360;
        if(!Double.isFinite(sweep)){
            if(!legacy)throw new PathLimit();
            throw new IllegalArgumentException("undefinedresult");
        }
        if(clockwise&&sweep>0) sweep=sweep%360==0?0:sweep%360-360;
        if(!clockwise&&sweep<0) sweep=sweep%360==0?0:sweep%360+360;
        if(!legacy){
            appendArc(x,y,radius,from%360,to%360,sweep,null,null,remaining);
            return;
        }
        // Compatibility preserves the previous cubic control points and joins.
        double count=Math.ceil(Math.abs(sweep)/90);
        if(count>Integer.MAX_VALUE) throw new IllegalArgumentException("limitcheck");
        if(count>remaining)throw new IllegalArgumentException("execution limit");
        int segments=(int)count;
        double a=Math.toRadians(from%360);
        double px=x+radius*Math.cos(a),py=y+radius*Math.sin(a);
        if(current==null) move(px,py);else if(!current.equals(point(px,py))) line(px,py);
        if(segments==0) return;
        double step=Math.toRadians(sweep/segments),k=4.0/3*Math.tan(step/4);
        for(int i=0;i<segments;i++) {
            tick.run();
            double b=a+step,ca=Math.cos(a),sa=Math.sin(a),cb=Math.cos(b),sb=Math.sin(b);
            curve(x+radius*(ca-k*sa),y+radius*(sa+k*ca),
                  x+radius*(cb+k*sb),y+radius*(sb-k*cb),
                  x+radius*cb,y+radius*sb);
            a=b;
        }
    }
    private static Point radial(double degrees){
        double radians=Math.toRadians(degrees);
        return new Point(Math.abs(degrees%180)==90?0:Math.cos(radians),degrees%180==0?0:Math.sin(radians));
    }
    // PLRM §8.2. Preserve complete revolutions. A zero sweep still contributes
    // a cubic. Tangent arcs supply both exact endpoints to avoid round trips.
    private void appendArc(double x,double y,double radius,double from,double to,double sweep,Point first,Point last,int remaining){
        int size=pathSize();
        double count=Math.max(1,Math.ceil(Math.abs(sweep)/90));
        // Reserve both a possible moveto after closepath and a connector.
        if(count>Integer.MAX_VALUE-size-2)throw new PathLimit();
        if(count>remaining)throw new IllegalArgumentException("execution limit");
        int n=(int)count;
        double step=sweep/n,handle=radius*(4.0/3*Math.tan(Math.toRadians(step)/4));
        Point direction=radial(from);
        boolean tangent=first!=null;
        if(!tangent)first=new Point(x+radius*direction.x(),y+radius*direction.y());
        Point oldCurrent=current,oldStart=start;
        try{
            if(current==null)move(first.x(),first.y());
            else if(!tangent||!current.equals(point(first.x(),first.y())))line(first.x(),first.y());
            for(int i=1;i<=n;i++){
                tick.run();
                Point next=radial(i==n?to:from+i*step);
                Point end=i==n&&tangent?last:new Point(x+radius*next.x(),y+radius*next.y());
                curve(first.x()-handle*direction.y(),first.y()+handle*direction.x(),
                        end.x()+handle*next.y(),end.y()-handle*next.x(),end.x(),end.y());
                first=end;
                direction=next;
            }
        }catch(IllegalArgumentException ex){
            // A later control point can exceed setbbox or overflow the CTM.
            if(packed!=null)packed.truncate(size);
            else path.subList(size,path.size()).clear();
            current=oldCurrent;start=oldStart;
            throw ex;
        }
    }
    void close() {
        if(current==null||profile!=LanguageLevel.COMPATIBILITY&&endsInClose())return;
        if(packed==null)path.add(new Close());else packed.close();
        current=start;
    }
    void clear() {clearPath();protectedPath=false;current=null;start=null;declaredBounds=null;constraint=null;}
    List<Segment> rectangles(double[] values) {
        var result=new ArrayList<Segment>();
        for(int i=0;i<values.length;i+=4) {
            double x=values[i],y=values[i+1],w=values[i+2],h=values[i+3];
            for(int j=0;j<5;j++) tick.run();
            // PLRM §4.6.5 requires the same winding for every subpath.
            boolean reverse=(w<0)!=(h<0);
            var horizontal=new Line(point(x+w,y));
            var vertical=new Line(point(x,y+h));
            result.add(new Move(point(x,y)));
            result.add(reverse?vertical:horizontal);
            result.add(new Line(point(x+w,y+h)));
            result.add(reverse?horizontal:vertical);
            result.add(new Close());
        }
        return result;
    }
    void tileClip(double[] values,boolean stencil){
        clipPath(rectangles(values),false,stencil);
        clear();
    }
    void rectClip(double[] values) {clipPath(rectangles(values),false);clear();}
    // Painting, clipping a pattern to a stroke, and hit tests must agree
    // on the same outline without changing currentlinewidth or currentpath.
    Drawing pathDrawing(List<Segment> segments,Paint paint){
        double penWidth=width;
        if(paint==Paint.STROKE&&strokeAdjust&&raster!=null&&!nullDevice&&
                (profile==LanguageLevel.LEVEL_2||profile==LanguageLevel.LEVEL_3)&&!(segments instanceof TextPath)){
            var fitted=StrokeAdjustment.fit(segments,width,matrix,raster,tick);
            if(fitted!=null){
                segments=fitted.path();
                penWidth=fitted.width();
            }else if(StrokeAdjustment.compoundPen(segments,matrix)){
                // Split dashes in the original metric, then expand once.
                // All renderers and geometry queries consume the same fill.
                var request=new Drawing(segments,paint,paintColor(),width,matrix,miterLimit,lineCap,lineJoin,dash,dashOffset);
                segments=new PortableStroke(request,100000,raster,tick).outline();
                paint=Paint.FILL;
            }
        }
        return new Drawing(segments,paint,paintColor(),penWidth,matrix,miterLimit,lineCap,lineJoin,dash,dashOffset,
                clip,null,null,paintInk(),colors.threshold());
    }
    void rectPaint(List<Segment> segments,Paint paint) {
        if(!nullDevice&&!colors.noInk&&suppressPaint==0&&!segments.isEmpty()){draw(pathDrawing(segments,paint),false);}
    }
    void clipSave(){if(clipSaves.size()>=128)throw new IllegalArgumentException("limitcheck: clip stack");clipSaves.add(new ClipSlot(clip,protectedClip));}
    void clipRestore(Saved boundary){
        if(clipSaves.isEmpty()){
            // PLRM §8.2, cliprestore. Borrow the saved clip without
            // consuming a graphics frame or its own clip stack.
            var target=boundary==null?saved.peek():boundary;
            if(target!=null){clip=target.clip();protectedClip=target.protectedClip();}
            return;
        }
        var savedClip=clipSaves.removeLast();
        clip=savedClip.value();protectedClip=savedClip.protectedClip();
    }
    void nullDevice(){nullDevice=true;clear();initGraphics();}
    boolean strokeAdjust(){return strokeAdjust;}
    void strokeAdjust(boolean value){strokeAdjust=value;}
    double smoothness(){return smoothness;}
    void smoothness(double value){smoothness=Math.clamp(value,0,1);}
    void setBounds(double x0,double y0,double x1,double y1){
        if(x0>x1||y0>y1)throw new IllegalArgumentException("rangecheck");
        double[] box=emptyBox();
        includePage(box,point(x0,y0));
        includePage(box,point(x0,y1));
        includePage(box,point(x1,y0));
        includePage(box,point(x1,y1));
        var bounds=new PathBox(box[0],box[1],box[2],box[3]);
        constraint=bounds.union(constraint);
        declaredBounds=bounds.union(declaredBounds);
    }
    void clip(boolean evenOdd) {
        clipPath(packed==null?path:packed.snapshot(),evenOdd);
        protectedClip|=protectedPath;
    }
    void clipPath(List<Segment> segments,boolean evenOdd) {clipPath(segments,evenOdd,false);}
    private void clipPath(List<Segment> segments,boolean evenOdd,boolean stencil) {
        int depth=0;
        for(var c=clip;c!=null;c=c.parent()) {tick.run();if(++depth>=128) throw new IllegalArgumentException("limitcheck");}
        for(int n=segments.size();n>0;n--) tick.run();
        clip=Clip.forPainting(segments,evenOdd,clip,stencil,profile);
    }
    void shade(Shading shade){if(!nullDevice&&suppressPaint==0){draw(Drawing.shade(colors.transfer.isIdentity()?shade:new TransferredShading(shade,colors.transfer),clip).withThreshold(colors.threshold()),false);}}
    /** Keep all actual emissions in one place. Non-painting operations never reach this hook. */
    void draw(Drawing drawing,boolean usesCurrentPath){
        if (pageSink instanceof Interpreter.AnalysisSink sink) sink.paintOrigin(drawings.size(),sourceOffset);
        drawings.add(drawing);
        atPageBoundary=false;
    }
    int sourceOffset=-1;
    int drawingCount(){return drawings.size();}
    Drawing drawing(int index){return drawings.get(index);}
    int emittedPages(){return emitted;}
    RasterImage markGlyphStencil(int before,Point origin){
        if(drawings.size()!=before+1||!colors.transfer.isIdentity()||patternSpace)return null;
        var drawing=drawings.getLast();
        var image=drawing.raster();
        if(image==null||image.format()!=RasterImage.Format.MASK8||drawing.clip()!=clip
                ||!drawing.color().equals(paintColor()))return null;
        var mask=new RasterImage(image,origin);
        drawings.set(before,Drawing.image(mask,drawing.color(),clip,drawing.ink()).withThreshold(drawing.threshold()));
        return mask;
    }
    void image(RasterImage raster){
        boolean stencil=raster.format()==RasterImage.Format.MASK8;
        if(nullDevice||colors.noInk&&stencil||suppressPaint!=0)return;
        var image=raster.format()==RasterImage.Format.CMYK8&&colors.screenTransfer!=null
                ?colors.screenTransfer.raster(raster,colors.requested):colors.transfer.raster(raster);
        Ink ink=switch(image.format()){
            case CMYK8 -> new Ink(0,0,0,0,colors.overprintMode,colors.overprint,null);
            case MASK8 -> paintInk();
            default -> null;
        };
        draw(Drawing.image(image,paintColor(),clip,ink).withThreshold(colors.threshold()),false);
    }
    private static final class GlyphBox {
        private double minX=Double.POSITIVE_INFINITY,minY=Double.POSITIVE_INFINITY;
        private double maxX=Double.NEGATIVE_INFINITY,maxY=Double.NEGATIVE_INFINITY;
        void include(Matrix m,Point p) {
            double x=m.a()*p.x()+m.c()*p.y()+m.e(), y=m.b()*p.x()+m.d()*p.y()+m.f();
            if(!Double.isFinite(x)||!Double.isFinite(y))throw new IllegalArgumentException("undefinedresult");
            minX=Math.min(minX,x); minY=Math.min(minY,y);
            maxX=Math.max(maxX,x); maxY=Math.max(maxY,y);
        }
        GlyphBounds bounds(){return minX<=maxX ? new GlyphBounds(minX,minY,maxX,maxY) : null;}
    }
    void paintGlyph(List<Segment> outline,Point origin,Matrix font){
        var m=matrix.concat(new Matrix(1,0,0,1,origin.x(),origin.y())).concat(font);
        // Compute the control box during validation so strip replay can skip whole glyphs.
        var box=new GlyphBox();
        // Keep the execution charge and fail eagerly even though placement is lazy.
        for(var segment:outline){
            tick.run();tick.run();
            switch(segment){
                case Move move -> box.include(m,move.point());
                case Line line -> box.include(m,line.point());
                case Curve curve -> {
                    box.include(m,curve.first());box.include(m,curve.second());box.include(m,curve.end());
                }
                case Close ignored -> {}
            }
        }
        if(!nullDevice&&!colors.noInk&&suppressPaint==0&&!outline.isEmpty()){
            draw(new Drawing(new TextPath(outline,m,box.bounds()),Paint.FILL,paintColor(),width,m,miterLimit,
                    lineCap,lineJoin,dash,dashOffset,clip,null,null,paintInk(),colors.threshold()),false);
        }
    }
    void paint(Paint paint){paint(paint,false);}
    void paint(Paint paint,boolean text) {
        for(int i=0;i<pathSize();i++) tick.run();
        if(!nullDevice&&!colors.noInk&&suppressPaint==0&&pathSize()!=0){var segments=packed==null?path:packed.snapshot();draw(pathDrawing(text?new TextPath(segments):segments,paint),true);}
        clear();
    }
    private static int lineStyle(double value) {
        if(value!=0&&value!=1&&value!=2) throw new IllegalArgumentException("rangecheck");
        return (int)value;
    }
    double width() {return width;}
    double miterLimit() {return miterLimit;}
    int lineCap() {return lineCap;}
    int lineJoin() {return lineJoin;}
    Color color() {return color;}
    void lineCap(double value) {lineCap=lineStyle(value);}
    void dash(Object source,List<Double> values,double offset) {
        dash(values,offset);
        dashSource=source;
    }
    void dash(List<Double> values,double offset) {
        double sum=0;
        for(double value:values) {if(value<0) throw new IllegalArgumentException("rangecheck");sum+=value;}
        if(!values.isEmpty()&&(sum<=0||!Double.isFinite(sum))) throw new IllegalArgumentException("rangecheck");
        dash=List.copyOf(values);dashSource=dash;dashOffset=offset;
    }
    List<Double> dash() {return dash;}
    Object dashSource(){return dashSource;}
    double dashOffset() {return dashOffset;}
    void lineJoin(double value) {lineJoin=lineStyle(value);}
    void miterLimit(double value) {if(value<1) throw new IllegalArgumentException("rangecheck");miterLimit=value;}
    void width(double w) {width=Math.abs(w);}
    void clearCustomSpace(){colors.customSpace=null;colors.customComponents=List.of();colors.spot=null;colors.noInk=false;}
    void rgb(double r,double g,double b) {clearCustomSpace();clearPattern();space=Space.DeviceRGB;color=new Color(clamp(r),clamp(g),clamp(b));}
    void gray(double value){clearCustomSpace();clearPattern();space=Space.DeviceGray;double g=clamp(value);color=new Color(g,g,g);}
    void cmyk(double c,double m,double y,double k){
        clearCustomSpace();clearPattern();space=Space.DeviceCMYK;cyan=clamp(c);magenta=clamp(m);yellow=clamp(y);black=clamp(k);
        color=cmykTransform==null?Color.fromCmyk(cyan,magenta,yellow,black):CmykColorTransform.convert(cmykTransform,cyan,magenta,yellow,black);
    }
    Space space(){return space;}
    void space(Space value){
        switch(value){case DeviceGray -> gray(0);case DeviceRGB -> rgb(0,0,0);case DeviceCMYK -> cmyk(0,0,0,1);}
    }
    double gray(){return space==Space.DeviceGray?color.red():0.3*color.red()+0.59*color.green()+0.11*color.blue();}
    double[] cmyk(){return switch(space){
        case DeviceGray -> new double[]{0,0,0,1-color.red()};
        case DeviceRGB -> {double c=1-color.red(),m=1-color.green(),y=1-color.blue(),min=Math.min(c,Math.min(m,y)),u=colors.under.value(min);yield new double[]{clamp(c-u),clamp(m-u),clamp(y-u),clamp(colors.black.value(min))};}
        case DeviceCMYK -> new double[]{cyan,magenta,yellow,black};
    };}
    private static double clamp(double x) {return Math.max(0,Math.min(1,x));}
    void requireCurrent() {if(current==null) throw new IllegalArgumentException("nocurrentpoint");}
}
