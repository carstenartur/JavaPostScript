package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.postscript.render.PortableSvg;
import io.github.carstenartur.postscript.render.PostScriptSource;
import io.github.carstenartur.document.DocumentJob;
import io.github.carstenartur.postscript.Interpreter.MaskSampling;
import org.teavm.jso.JSExport;
import io.github.carstenartur.postscript.VirtualPrinter;
import org.teavm.classlib.PlatformDetector;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.ExecutionProfile;
import io.github.carstenartur.postscript.DebugSession;
import io.github.carstenartur.postscript.LanguageLevel;
import io.github.carstenartur.document.raster.RasterPage;

/** Same core as the JVM; browser adapter has no filesystem or desktop codec capabilities. */
public final class BrowserApi {
    private BrowserApi(){}
    private static VirtualPrinter printer=printer("JavaPostScript",0,0,null);
    private static VirtualPrinter printer(String name,int serial,int offset,Long time){
        var runtime=PlatformDetector.isJavaScript()?VirtualPrinter.Runtime.JavaScript:
                PlatformDetector.isWebAssemblyGC()?VirtualPrinter.Runtime.WebAssembly:VirtualPrinter.Runtime.JVM;
        return new VirtualPrinter(name,serial,offset,time,runtime);
    }
    @JSExport public static void configurePrinter(String name,int serial,int offset,String time){
        printer=printer(name,serial,offset,time.isEmpty()?null:Long.valueOf(time));
        closeDebugger();
    }
    public static void main(String[] args) {}
    @org.teavm.jso.JSFunctor
    public interface SvgPages extends org.teavm.jso.JSObject { void page(int number,String svg); }

    /** Deliver each completed SVG synchronously without retaining the document. */
    @JSExport public static int renderPortableSvg(String source,int budget,double width,double height,
                                                  SvgPages pages) throws java.io.IOException {
        if(budget<=0 || budget>1_000_000 || source.length()>1_000_000 ||
                !(width>0 && width<=20000 && height>0 && height<=20000) || pages==null)
            throw new IllegalArgumentException("browser limits");
        var target=new io.github.carstenartur.document.svg.SvgTarget(pages::page);
        return DocumentJob.run(PostScriptSource.program(interpreter(budget),source,width,height),
                target,DocumentJob.Limits.DEFAULT).pages();
    }

    /** Validate the directory without sending a potentially large TIFF to TeaVM. */
    @JSExport
    public static String epsDirectory(String prefix, int size) {
        var file = io.github.carstenartur.postscript.eps.EpsContainer.parseHeader(bytes(prefix, 30), size);
        return file.postScript().offset() + "," + file.postScript().length() + ","
                + file.tiff().offset() + "," + file.tiff().length() + ","
                + file.wmf().offset() + "," + file.wmf().length();
    }

    private static io.github.carstenartur.postscript.eps.EpsReader.StreamingDocument eps(
            Interpreter vm, String source) {
        var reader = new io.github.carstenartur.postscript.eps.EpsReader(vm, 1_000_000);
        return new io.github.carstenartur.postscript.eps.EpsReader.StreamingDocument(
                source, reader.inspectProgram(bytes(source, 1_000_000)));
    }

    /** Inspect DSC without executing the program. */
    @JSExport
    public static String epsBounds(String source) {
        var box = eps(interpreter(1_000_000), source).viewport();
        return box.x() + "," + box.y() + "," + box.width() + "," + box.height();
    }

    // Each dedicated Wasm converter owns its own static storage, separate
    // from the shared SVG, raster and unprofiled EPS entry points.
    private static io.github.carstenartur.postscript.CmykColorTransform epsColors;

    @JSExport
    public static void configureEpsColors(int grid, String samples) {
        if (epsColors != null) throw new IllegalStateException("EPS colors already configured");
        epsColors = new io.github.carstenartur.postscript.SampledCmykTransform(grid, bytes(samples, 600000));
    }

    @JSExport
    public static String renderEpsPdf(String source, int budget, String fonts) throws java.io.IOException {
        if (budget <= 0 || budget > 1_000_000) throw new IllegalArgumentException("browser limits");
        if (fonts == null || fonts.isEmpty()) return epsPdf(interpreter(budget, new io.github.carstenartur.postscript.PortableTrueType(), epsColors), source);
        var provider = fontMap(fonts);
        try {
            return epsPdf(interpreter(budget, provider, epsColors), source);
        } finally {
            if (provider instanceof io.github.carstenartur.postscript.HostFontMap map) map.close();
        }
    }

    private static String epsPdf(Interpreter vm, String source) throws java.io.IOException {
        var document = eps(vm, source);
        var box = document.viewport();
        if (box.width() > 14400 || box.height() > 14400)
            throw new IllegalArgumentException("EPS page exceeds 14400 points");
        var page = new io.github.carstenartur.postscript.render.PostScriptPage(
                document.interpret(vm), box.width(), box.height());
        var out = new java.io.ByteArrayOutputStream();
        var pdf = new io.github.carstenartur.document.pdf.PdfDocument(out, null, null, null, 32L << 20);
        DocumentJob.run(sink -> sink.accept(new CroppedPage(page, box.x(), box.y())),
                pdf, DocumentJob.Limits.DEFAULT);
        return out.toString(java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    private record CroppedPage(io.github.carstenartur.document.Page page, double x, double y)
            implements io.github.carstenartur.document.Page {
        @Override public double width() { return page.width(); }
        @Override public double height() { return page.height(); }
        @Override public void replay(Canvas canvas) throws java.io.IOException {
            // The portable page flips PostScript's y axis about its height.
            canvas.transform(1, 0, 0, 1, -x, y);
            page.replay(canvas);
        }
    }

    /** Binary strings transport raw ICC and ID bytes. Returns a binary PDF string.
     * Use null for both parameters for ordinary PDF. */
    @JSExport
    public static String renderVectorPdf(String source,int budget,double width,double height,
                                         String profile,String id) throws java.io.IOException {
        if(budget<=0 || budget>1_000_000 || source.length()>1_000_000 ||
                !(width>0 && width<=20000 && height>0 && height<=20000) ||
                (profile==null)!=(id==null))
            throw new IllegalArgumentException("browser limits");
        var out=new java.io.ByteArrayOutputStream();
        var pdf=new io.github.carstenartur.document.pdf.PdfDocument(out,null,
                bytes(profile,1<<24),bytes(id,16),32L<<20);
        var interpreter=interpreter(budget);
        DocumentJob.run(PostScriptSource.program(interpreter,source,width,height),pdf,DocumentJob.Limits.DEFAULT);
        return out.toString(java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    private static io.github.carstenartur.postscript.Interpreter interpreter(int budget) {
        return interpreter(budget,new io.github.carstenartur.postscript.PortableTrueType());
    }

    private static io.github.carstenartur.postscript.Interpreter interpreter(int budget,
            io.github.carstenartur.postscript.FontMetricsProvider provider) {
        return interpreter(budget, provider, null);
    }

    private static Interpreter interpreter(int budget,
            io.github.carstenartur.postscript.FontMetricsProvider provider,
            io.github.carstenartur.postscript.CmykColorTransform transform) {
        return new io.github.carstenartur.postscript.Interpreter(budget,
                provider,1000000,budget,budget,
                new io.github.carstenartur.postscript.PortableJpegDecoder(),transform,null,
                new io.github.carstenartur.postscript.PortablePathResolver(),MaskSampling.HONOR_HINT).withPrinter(printer);
    }

    /** One page, opaque white background, binary RGBA bytes in row-major order. */
    @JSExport
    public static String renderRgba(String source,int budget,double width,double height,
                                    int columns,int rows) throws java.io.IOException {
        return renderRgbaBand(source,budget,width,height,columns,rows,0,rows);
    }

    private record Cached(String source,int budget,double width,double height,
                          io.github.carstenartur.document.Page page){}
    private static Cached cached;
    private static io.github.carstenartur.document.raster.RasterPage.BandReader reader;
    private static io.github.carstenartur.postscript.CmykColorTransform rasterColors;

    @JSExport public static void setRasterCmyk(int grid,String table){
        if(grid!=0 && (grid<2 || grid>21 || table==null || table.length()!=3*grid*grid*grid*grid))
            throw new IllegalArgumentException("CMYK table size");
        rasterColors=grid==0?null:new io.github.carstenartur.postscript.SampledCmykTransform(grid,bytes(table,600000));
        clearRasterPage();
    }

    /** Parse once and avoid moving the source across the Wasm boundary on every strip. */
    @JSExport public static void openRaster(String source,int budget,double width,double height)
            throws java.io.IOException {
        clearRasterPage();
        prepare(source,budget,width,height);
    }

    /** First-page preview on a concrete device. The caller specifies a hard operation ceiling. */
    @JSExport public static void openFirstRaster(String source,int budget,int columns,int rows,double dpi){
        openRasterPage(source,budget,columns,rows,dpi,1);
    }

    @JSExport public static void openRasterPage(String source,int budget,int columns,int rows,double dpi,int number){
        clearRasterPage();
        validateDevice(source,budget,columns,rows,dpi,120_000_000);
        double scale=dpi/72;
        var device=new io.github.carstenartur.postscript.Interpreter.RasterDevice(0,0,scale,columns,rows);
        var vm=rasterInterpreter(budget,source.length(),(long)columns*rows,device);
        var first=vm.renderPageStreaming(new java.io.ByteArrayInputStream(bytes(source,10_000_000)),number);
        var page=new io.github.carstenartur.postscript.render.PostScriptPage(first,columns/scale,rows/scale);
        cached=new Cached(null,budget,columns/scale,rows/scale,page);
    }

    /** Replay the selected device page as SVG. No raster fallback or interpreter restart. */
    @JSExport public static String selectedSvg() throws java.io.IOException {
        if(cached==null)throw new IllegalStateException("Select a page first");
        String[] result=new String[1];
        var target=new io.github.carstenartur.document.svg.SvgTarget((n,value)->result[0]=value);
        DocumentJob.run(sink->sink.accept(cached.page()),target,DocumentJob.Limits.DEFAULT);
        return result[0];
    }

    private static void validateDevice(String source,int budget,int columns,int rows,double dpi,int ceiling){
        if(source==null || !(dpi>0 && dpi<=9600) || columns<1 || rows<1 || columns>16384 || rows>32768 ||
                (long)columns*rows>100_000_000L || budget<1 || budget>ceiling || source.length()>10_000_000)
            throw new IllegalArgumentException("Invalid device budget");
    }

    private static RasterJob job;
    private static final class RasterJob {
        final byte[] source;
        final int budget;
        final Interpreter.RasterDevice device;
        final double width,height;
        Interpreter.PageCursor cursor;
        int current;
        Interpreter.PageCursor saved;
        int savedNumber;
        Cached savedPage;
        void releaseCheckpoint(){
            if(saved!=null)saved.close();
            saved=null;
            savedPage=null;
        }
        RasterJob(String program,int limit,int columns,int rows,double dpi){
            source=bytes(program,10_000_000);
            budget=limit;
            double scale=dpi/72;
            width=columns/scale;
            height=rows/scale;
            device=new Interpreter.RasterDevice(0,0,scale,columns,rows);
        }
        void close(){
            if(cursor!=null)cursor.close();
            cursor=null;
        }
    }

    /** Explicit single-worker session. No source strings or completed page list are cached. */
    @JSExport public static void openRasterJob(String source,int budget,int columns,int rows,double dpi){
        clearRasterPage();
        validateDevice(source,budget,columns,rows,dpi,120_000_000);
        job=new RasterJob(source,budget,columns,rows,dpi);
    }

    /** Explicitly opt into the larger execution budget for trusted local print jobs. */
    @JSExport public static void openTrustedRasterJob(String source,int budget,int columns,int rows,double dpi){
        clearRasterPage();
        validateDevice(source,budget,columns,rows,dpi,600_000_000);
        job=new RasterJob(source,budget,columns,rows,dpi);
    }

    /**
     * Pin one resumable state and its page. Transfer ownership rather than
     * aliasing mutable VM objects. The next forward seek pays one replay.
     * The cap counts logical VM units, not JVM heap or image bytes.
     */
    @JSExport public static boolean pinRasterPage(int maxUnits){
        var active=job;
        if(active==null || cached==null)throw new IllegalStateException("Select a page first");
        if(maxUnits<1 || maxUnits>4_000_000)throw new IllegalArgumentException("Invalid checkpoint budget");
        if(active.cursor==null || !active.cursor.canAdvance() || active.cursor.liveVmUnits()>maxUnits)return false;
        active.releaseCheckpoint();
        active.saved=active.cursor;
        active.savedPage=cached;
        active.savedNumber=active.current;
        active.cursor=null;
        return true;
    }

    @JSExport public static void dropRasterCheckpoint(){
        if(job!=null)job.releaseCheckpoint();
    }

    /** False after end of input or a page yielded inside a multi-output instruction. */
    @JSExport public static boolean canAdvanceRasterJob() {
        return job!=null && job.cursor!=null && job.cursor.canAdvance();
    }

    /** Returns -1 only on clean end of input. An interpreter failure still propagates. */
    @JSExport public static int trySelectRasterPage(int number) {
        return trySelect(number);
    }

    @org.teavm.jso.JSFunctor
    public interface AnalysisSink extends org.teavm.jso.JSObject { void accept(String json); }

    /** Stream actual output (including pages generated inside loops) in one execution.
     * Workers must discard their provisional rows if this method fails. */
    @JSExport public static int analyzePages(String source, int budget, int columns, int rows,
                                              double dpi, AnalysisSink callback) throws java.io.IOException {
        validateDevice(source,budget,columns,rows,dpi,600_000_000);
        if (callback == null) throw new IllegalArgumentException("Expected a page callback");
        var scan = new RasterJob(source,budget,columns,rows,dpi);
        var vm = rasterInterpreter(budget,scan.source.length,(long)columns*rows,scan.device);
        var input = PostScriptSource.analysis(vm,new java.io.ByteArrayInputStream(scan.source),
                scan.width,scan.height,false,page -> {});
        return io.github.carstenartur.document.analysis.JobAnalyzer.scan(input,
                new DocumentJob.Limits(10000,500_000_000L,8_000_000_000L,4_000_000),
                columns,rows,side -> callback.accept(
                        io.github.carstenartur.document.analysis.JobReports.pageJson(side))).pages();
    }

    @org.teavm.jso.JSFunctor
    public interface ReviewSink extends org.teavm.jso.JSObject { void accept(String json,String metadata); }

    /** Opt in to local search, imposition and object locations without changing report exports. */
    @JSExport public static int reviewPages(String source,int budget,int columns,int rows,
                                            double dpi,ReviewSink callback) throws java.io.IOException {
        validateDevice(source,budget,columns,rows,dpi,600_000_000);
        if (callback==null) throw new IllegalArgumentException("Expected a review callback");
        var scan=new RasterJob(source,budget,columns,rows,dpi);
        var vm=rasterInterpreter(budget,scan.source.length,(long)columns*rows,scan.device);
        var study=new ViewerStudy(callback);
        var input=PostScriptSource.analysis(vm,new java.io.ByteArrayInputStream(scan.source),
                scan.width,scan.height,false,study.capture);
        return io.github.carstenartur.document.analysis.JobAnalyzer.scan(input,
                new DocumentJob.Limits(10000,500_000_000L,8_000_000_000L,4_000_000),
                columns,rows,study).pages();
    }

    /** Align page fingerprints for two identical raster viewports. */
    @JSExport public static String alignPrintPages(String first,String second) {
        var matches=io.github.carstenartur.document.analysis.PageAlignment.align(
                fingerprints(first),fingerprints(second));
        var json=new StringBuilder("[");
        for (var pair:matches) {
            if (json.length()>1) json.append(',');
            json.append('[').append(pair.left()).append(',').append(pair.right())
                    .append(",\"").append(pair.kind().name()).append("\",").append(pair.ambiguous()).append(']');
        }
        return json.append(']').toString();
    }

    private static java.util.List<String> fingerprints(String values) {
        if (values==null || values.isEmpty() || values.length()>640_000 || values.length()%64!=0)
            throw new IllegalArgumentException("Invalid page fingerprint count");
        var keys=new java.util.ArrayList<String>(values.length()/64);
        for (int i=0;i<values.length();i+=64) keys.add(values.substring(i,i+64));
        return keys;
    }

    /** Inspect a selected page without re-executing the input. */
    @JSExport public static String selectedAnalysis() throws java.io.IOException {
        if (cached == null || job == null) throw new IllegalStateException("Select a job page first");
        var side = io.github.carstenartur.document.analysis.JobAnalyzer.inspect(cached.page(),
                job.current,job.device.width(),job.device.height(),0);
        return io.github.carstenartur.document.analysis.JobReports.pageJson(side);
    }

    /** 0 restart, 1 forward continuation, 2 current page, 3 restored checkpoint. */
    @JSExport public static int selectRasterPage(int number){
        int status=trySelect(number);
        if(status<0)throw new IllegalArgumentException("missing page");
        return status;
    }

    /** Consume the trailer, check for extra output and release the entire job. */
    @JSExport public static boolean finishRasterJob(){
        try{
            if(job==null || cached==null)throw new IllegalStateException("Select a page first");
            return trySelect(job.current+1)<0;
        }finally{
            clearRasterPage();
        }
    }

    private static int trySelect(int number){
        var active=job;
        if(active==null)throw new IllegalStateException("No open job");
        if(number<1)throw new IllegalArgumentException("Invalid page");
        if(active.current==number && cached!=null)return 2;
        reader=null;
        cached=null;
        boolean reuse=number>active.current && active.cursor!=null && active.cursor.canAdvance();
        boolean restore=active.saved!=null && active.current!=active.savedNumber &&
                number>=active.savedNumber && (!reuse || active.savedNumber>active.current);
        try{
            if(restore){
                active.close();
                active.cursor=active.saved;
                active.saved=null;
                active.current=active.savedNumber;
                var restored=active.savedPage;
                active.savedPage=null;
                if(number==active.current){
                    cached=restored;
                    return 3;
                }
            }else if(!reuse){
                active.close();
                var vm=rasterInterpreter(active.budget,active.source.length,
                        (long)active.device.width()*active.device.height(),active.device);
                active.cursor=vm.openPages(new java.io.ByteArrayInputStream(active.source));
            }
            var model=active.cursor.advanceOrNull(number);
            if(model==null)return -1;
            cached=new Cached(null,active.budget,active.width,active.height,
                    new io.github.carstenartur.postscript.render.PostScriptPage(model,active.width,active.height));
            active.current=number;
            return restore?3:reuse?1:0;
        }catch(RuntimeException failure){
            active.close();
            throw failure;
        }
    }

    private static io.github.carstenartur.postscript.Interpreter rasterInterpreter(int budget,
            int length,long outputPixels,io.github.carstenartur.postscript.Interpreter.RasterDevice device){
        int pixels=(int)Math.min(8_000_000L,Math.max(1_000_000L,Math.max(4L*length,outputPixels)));
        return new io.github.carstenartur.postscript.Interpreter(budget,rasterFonts,
                10_000_000,Math.min(25_000_000,4*pixels),pixels,
                new io.github.carstenartur.postscript.PortableJpegDecoder(rasterMemory),rasterColors,
                new io.github.carstenartur.postscript.VirtualFileSystem(java.util.Map.of(),java.util.Set.of("%stdout"),1048576),
                new io.github.carstenartur.postscript.PortablePathResolver(),MaskSampling.HONOR_HINT,device).withPrinter(printer);
    }

    /** Show one selected paint with its clip on white. Do not disturb the navigation cursor. */
    @JSExport public static String readOperationBand(int operation,int columns,int rows,int top,int count)
            throws java.io.IOException {
        if (cached==null || !(cached.page() instanceof io.github.carstenartur.postscript.render.PostScriptPage page))
            throw new IllegalStateException("Select a page first");
        var model=page.model();
        if (operation<0 || operation>=model.drawings().size())
            throw new IllegalArgumentException("Invalid paint index");
        var isolated=new io.github.carstenartur.postscript.GraphicsModel.Page(
                java.util.List.of(model.drawings().get(operation)),model.pageSize(),model.sides());
        var view=new io.github.carstenartur.postscript.render.PostScriptPage(isolated,page.width(),page.height());
        return RasterPage.rgbaBand(view,columns,rows,top,count,null,null);
    }

    @JSExport public static String readRasterBand(int columns,int rows,int top,int count)
            throws java.io.IOException {
        return band(columns,rows,top,count,null);
    }

    @JSExport public static void streamRasterBand(int columns,int rows,int top,int count,Chunks sink)
            throws java.io.IOException {
        if(sink==null)throw new IllegalArgumentException("Expected a pixel sink");
        band(columns,rows,top,count,sink);
    }

    /** Receives opaque little-endian RGBA words. Only the first n are valid. */
    @org.teavm.jso.JSFunctor
    public interface Pixels extends org.teavm.jso.JSObject {
        void put(int offset,int n,int a,int b,int c,int d,int e,int f,int g,int h);
    }

    /** Emits opaque RGBA words and returns the report from the very same rasterization. */
    @JSExport public static String previewWithAnalysis(Pixels out) throws java.io.IOException {
        if (cached==null || job==null) throw new IllegalStateException("Select a job page first");
        if (out==null) throw new IllegalArgumentException("Expected a pixel sink");
        var side=io.github.carstenartur.document.analysis.JobAnalyzer.preview(cached.page(),
                job.current,job.device.width(),job.device.height(),out::put);
        return io.github.carstenartur.document.analysis.JobReports.pageJson(side);
    }

    @JSExport public static void copyRasterBand(int columns,int rows,int top,int count,Pixels out)
            throws java.io.IOException {
        if(cached==null)throw new IllegalStateException("No prepared page");
        if(reader==null || !reader.fits(columns,rows,count))
            reader=new RasterPage.BandReader(cached.page,columns,rows,count);
        var active=reader;
        reader=null;
        var page=cached;
        active.packed(top,count,out::put);
        if(cached==page)reader=active;
    }

    private static String band(int columns,int rows,int top,int count,Chunks sink)throws java.io.IOException{
        if(cached==null)throw new IllegalStateException("No prepared page");
        if(reader==null || !reader.fits(columns,rows,count))
            reader=new io.github.carstenartur.document.raster.RasterPage.BandReader(cached.page,columns,rows,count);
        var active=reader;
        reader=null;
        var page=cached;
        String band=null;
        if(sink==null)band=active.read(top,count);
        else active.stream(top,count,sink::accept);
        if(cached==page)reader=active;
        return band;
    }

    @JSExport public static void clearRasterPage(){
        cached=null;
        reader=null;
        dropRasterCheckpoint();
        if(job!=null)job.close();
        job=null;
    }

    private static io.github.carstenartur.document.Page prepare(String source,int budget,double width,double height)
            throws java.io.IOException {
        if(budget<=0 || budget>120_000_000 || source.length()>10_000_000 ||
                !(width>0 && width<=20000 && height>0 && height<=20000))
            throw new IllegalArgumentException("browser limits");
        if(cached!=null && cached.budget==budget && cached.width==width && cached.height==height
                && source.equals(cached.source))return cached.page;
        clearRasterPage();
        var vm=rasterInterpreter(budget,source.length(),(long)(width*height*16),null);
        var pages=vm.renderPagesStreaming(source);
        if(pages.size()!=1)throw new IllegalArgumentException("Expected one page");
        var page=new io.github.carstenartur.postscript.render.PostScriptPage(pages.getFirst(),width,height);
        cached=new Cached(source,budget,width,height,page);
        return page;
    }

    @JSExport
    public static String renderRgbaBand(String source,int budget,double width,double height,
                                        int columns,int rows,int top,int bandHeight) throws java.io.IOException {
        return io.github.carstenartur.document.raster.RasterPage.rgbaBand(
                prepare(source,budget,width,height),
                columns,rows,top,bandHeight,null,null);
    }

    @org.teavm.jso.JSFunctor
    public interface Chunks extends org.teavm.jso.JSObject {
        void accept(String binary);
    }

    @JSExport public static void exportRaster(String source,int budget,double width,double height,
            int columns,int rows,int bandHeight,boolean pdf,Chunks sink)throws java.io.IOException {
        var encoder=new io.github.carstenartur.document.pdf.RasterExport(columns,rows,bandHeight);
        var page=prepare(source,budget,width,height);
        var out=new java.io.BufferedOutputStream(new java.io.OutputStream(){
            @Override public void write(int value){write(new byte[]{(byte)value},0,1);}
            @Override public void write(byte[] buffer,int offset,int size){
                sink.accept(new String(buffer,offset,size,java.nio.charset.StandardCharsets.ISO_8859_1));
            }
        },65536);
        if(pdf)encoder.pdf(page,out);
        else encoder.png(page,out);
        out.flush();
    }

    private static byte[] bytes(String s,int limit) {
        if(s==null)return null;
        if(s.length()>limit)throw new IllegalArgumentException("binary input too large");
        var data=new byte[s.length()];
        for(int i=0;i<data.length;i++){
            if(s.charAt(i)>255)throw new IllegalArgumentException("invalid binary string");
            data[i]=(byte)s.charAt(i);
        }
        return data;
    }

    // One session per isolated worker. Replacement also releases open filter handles.
    private static DebugSession session;
    private static String sessionSource;
    private static int sessionLevel;

    @JSExport
    public static void closeDebugger(){
        if(session!=null)session.close();
        session=null;
        sessionSource=null;
        preview=null;
    }

    @JSExport
    public static String sessionSvg(String source,int level,int step,int resume,String stops,
            double x,double y,double width,double height,boolean trace,String trigger,String argument,
            String access,String key,int maxDepth){
        var offsets=debugStops(source,stops,width,height);
        if(session==null || sessionLevel!=level || !source.equals(sessionSource)){
            closeDebugger();
            var vm=interpreter(100000).withLanguageLevel(level==0?LanguageLevel.COMPATIBILITY:LanguageLevel.of(level));
            session=vm.portableDebugger(source);
            sessionSource=source;
            sessionLevel=level;
        }
        preview=null;
        var condition=trigger.isEmpty()?null:new ExecutionProfile.Condition(ExecutionProfile.Trigger.valueOf(trigger),argument);
        var watch=new DebugSession.Watch(DebugSession.Access.valueOf(access),key);
        var stop=session.seek(new DebugSession.Request(step,resume,offsets,trace,condition,watch,maxDepth));
        var output=debugOutput(stop.frame(),x,y,width,height,true);
        if(trace)preview=new DrawingPreview(new Interpreter.Inspection(stop.frame(),stop.drawings()),
                new io.github.carstenartur.postscript.render.Viewport(x,y,width,height));
        return DebugOutput.header(stop)+(stop.profile()==null?"":ProfileOutput.header(stop.profile()))+output;
    }

    /** Explicit execution only. Each profile gets a fresh VM and the same job budget. */
    @JSExport
    public static String levelProbe(String source,int level){
        debugStops(source,"",1,1);
        var f=interpreter(100000).withLanguageLevel(LanguageLevel.of(level)).debug(source,100000,-1);
        var out=new StringBuilder("{\"step\":").append(f.step()).append(",\"offset\":").append(f.offset())
                .append(",\"operands\":").append(f.operands()).append(",\"drawings\":").append(f.page().drawings().size());
        ProfileOutput.quote(out.append(",\"failure\":"),f.failure()==null?"":f.failure());
        return out.append('}').toString();
    }

    /** Backwards-compatible single-stop entry point. */
    @JSExport
    public static String debugSvg(String source,int step,int breakpoint){
        if(source.length()>50000)throw new IllegalArgumentException("source limit");
        var frame=interpreter(100000).debug(source,step,breakpoint);
        return debugOutput(frame,0,0,480,480,false);
    }

    @JSExport
    public static String inspectSvg(String source,int step,int resume,String stops,
                                    double x,double y,double width,double height) {
        var offsets=debugStops(source,stops,width,height);
        var frame=interpreter(100000).debug(source,step,resume,offsets);
        return debugOutput(frame,x,y,width,height,true);
    }

    private static java.util.Set<Integer> debugStops(String source,String stops,double width,double height) {
        if(source.length()>262144 || stops.length()>16384 || width>20000 || height>20000)
            throw new IllegalArgumentException("debug limits");
        var offsets=new java.util.HashSet<Integer>();
        if(!stops.isEmpty())for(String text:stops.split(",")){
            int offset=Integer.parseInt(text);
            if(offset<0 || offset>=source.length())throw new IllegalArgumentException("invalid breakpoint");
            offsets.add(offset);
        }
        return offsets;
    }

    // Only the optional inspection worker retains the current page.
    private static DrawingPreview preview;

    @JSExport
    public static String traceSvg(String source, int step, int resume, String stops,
                                  double x, double y, double width, double height) {
        preview = null;
        var offsets = debugStops(source, stops, width, height);
        var inspection = interpreter(100000).inspect(source, step, resume, offsets);
        var output = debugOutput(inspection.frame(), x, y, width, height, true);
        preview = new DrawingPreview(inspection,
                new io.github.carstenartur.postscript.render.Viewport(x, y, width, height));
        return inspection.drawings().size() + "\n" + output;
    }

    @JSExport
    public static String profileSvg(String source, int step, int resume, String stops,
            double x, double y, double width, double height, boolean trace, String trigger, String argument) {
        preview = null;
        var offsets = debugStops(source, stops, width, height);
        var condition = new io.github.carstenartur.postscript.ExecutionProfile.Condition(
                io.github.carstenartur.postscript.ExecutionProfile.Trigger.valueOf(trigger), argument);
        var profile = interpreter(100000).profile(source, step, resume, offsets, trace, condition);
        var output = debugOutput(profile.frame(), x, y, width, height, true);
        if (trace) {
            var inspection = new Interpreter.Inspection(profile.frame(), profile.drawings());
            preview = new DrawingPreview(inspection,
                    new io.github.carstenartur.postscript.render.Viewport(x, y, width, height));
        }
        return ProfileOutput.header(profile) + output;
    }

    @JSExport
    public static String pickDrawing(double x, double y, double pixel) {
        return DrawingPreview.indices(preview.session().at(x, y, pixel));
    }

    @JSExport
    public static String findDrawings(int offset) {
        return DrawingPreview.indices(preview.session().from(offset));
    }

    @JSExport
    public static String describeDrawing(int index, String selection) {
        return preview.describe(index, selection);
    }

    private static String debugOutput(io.github.carstenartur.postscript.Interpreter.DebugFrame frame,
                                      double x,double y,double width,double height,boolean extended){
        var matrix=frame.matrix();
        var rgb=frame.color();
        var svg=new io.github.carstenartur.postscript.render.SvgRenderer().render(frame.page(),
                new io.github.carstenartur.postscript.render.Viewport(x,y,width,height));
        var out=new StringBuilder();
        out.append(frame.step()).append('\n').append(frame.offset()).append('\n')
            .append(field(frame.next())).append('\n').append(frame.operands()).append('\n')
            .append(frame.dictionaries()).append('\n').append(frame.procedures()).append('\n')
            .append(frame.remaining()).append('\n').append(frame.width()).append('\n')
            .append(matrix.a()).append(' ').append(matrix.b()).append(' ').append(matrix.c()).append(' ')
            .append(matrix.d()).append(' ').append(matrix.e()).append(' ').append(matrix.f()).append('\n')
            .append(rgb.red()).append(' ').append(rgb.green()).append(' ').append(rgb.blue()).append('\n')
            .append(frame.failure()==null?"":field(frame.failure())).append('\n');
        for(String item:frame.stack())out.append(field(item)).append('\t');
        out.append('\n');
        if(extended){
            out.append(frame.hit()?1:0).append('\n');
            for(var call:frame.calls()){
                out.append(call.offset()).append('\t').append(call.index()).append('\t')
                    .append(call.length()).append('\t').append(field(call.name())).append('\n');
            }
            var known=new java.util.IdentityHashMap<io.github.carstenartur.postscript.Interpreter.DebugDictionary,Integer>();
            for(int i=0;i<frame.scopes().size();i++){
                var scope=frame.scopes().get(i);
                Integer earlier=known.put(scope,i);
                if(earlier!=null)out.append('@').append(earlier);
                else {
                    out.append(scope.name());
                    for(String entry:scope.entries()){
                        if(out.length()+entry.length()>4000000)throw new IllegalArgumentException("debug output limit");
                        out.append('\t').append(field(entry));
                    }
                }
                out.append('\n');
            }
            return out.append(svg).toString();
        }
        for(String item:frame.bindings())out.append(field(item)).append('\t');
        return out.append('\n').append(svg).toString();
    }

    static String field(String s){
        return s.replace('\n',' ').replace('\r',' ').replace('\t',' ');
    }

    @JSExport
    public static String renderSvg(String source,int budget,double x,double y,double width,double height,String fonts,int grid,String samples,boolean nearestMask){
        return renderSvgAtLevel(source,budget,x,y,width,height,fonts,grid,samples,nearestMask,0);
    }

    /** Opt-in scratch space lasts for one render and never touches host files. */
    @JSExport
    public static String renderSvgWithScratch(String source,int budget,double x,double y,double width,double height,int level){
        if(budget<=0||budget>1_000_000||source.length()>1_000_000||width>20000||height>20000)
            throw new IllegalArgumentException("browser limits");
        return PortableSvg.render(source,budget,x,y,width,height,fontMap(""),null,
                MaskSampling.HONOR_HINT,LanguageLevel.of(level),
                io.github.carstenartur.postscript.VirtualFileSystem.scratch(1_000_000));
    }

    @JSExport
    public static String renderSvgAtLevel(String source,int budget,double x,double y,double width,double height,
                                          String fonts,int grid,String samples,boolean nearestMask,int level){
        if(budget<=0||budget>1_000_000||source.length()>1_000_000||width>20000||height>20000)
            throw new IllegalArgumentException("browser limits");
        io.github.carstenartur.postscript.CmykColorTransform transform=null;
        if(grid!=0){
            if(grid<2||grid>21||samples==null||samples.length()!=3*grid*grid*grid*grid)
                throw new IllegalArgumentException("CMYK table size");
            byte[] data=new byte[samples.length()];
            for(int i=0;i<data.length;i++)data[i]=(byte)samples.charAt(i);
            transform=new io.github.carstenartur.postscript.SampledCmykTransform(grid,data);
        }
        return PortableSvg.render(source,budget,x,y,width,height,fontMap(fonts),transform,
                nearestMask?MaskSampling.NEAREST:MaskSampling.HONOR_HINT,
                level==0?LanguageLevel.COMPATIBILITY:LanguageLevel.of(level));
    }

    private static io.github.carstenartur.document.MemoryBudget rasterMemory=
            new io.github.carstenartur.document.MemoryBudget(88L<<20);
    private static io.github.carstenartur.postscript.FontMetricsProvider rasterFonts=
            new io.github.carstenartur.postscript.PortableTrueType();

    /** Install a bounded font set on this worker and invalidate its last page. */
    @JSExport public static void setRasterFonts(String fonts){
        var memory=new io.github.carstenartur.document.MemoryBudget(88L<<20);
        var replacement=fontMap(fonts,memory);
        clearRasterPage();
        if(rasterFonts instanceof io.github.carstenartur.postscript.HostFontMap old)old.close();
        rasterMemory=memory;
        rasterFonts=replacement;
    }

    private static io.github.carstenartur.postscript.FontMetricsProvider fontMap(String fonts){
        return fontMap(fonts,new io.github.carstenartur.document.MemoryBudget(64L<<20));
    }

    private static io.github.carstenartur.postscript.FontMetricsProvider fontMap(String fonts,
            io.github.carstenartur.document.MemoryBudget memory){
        if(fonts==null)fonts="";
        if(fonts.length()>8_006_000)throw new IllegalArgumentException("font limits");
        var supplied=new java.util.HashMap<String,byte[]>();
        for(int at=0;at<fonts.length();){
            int end=fonts.indexOf(':',at);
            if(end<=at||end-at>128||supplied.size()>=35)throw new IllegalArgumentException("font name");
            String name=fonts.substring(at,end);
            int next=fonts.indexOf(':',end+1);
            if(next<0||next-end>8)throw new IllegalArgumentException("font length");
            int size=Integer.parseInt(fonts.substring(end+1,next));
            at=next+1;
            if(size<=0||size>1_000_000||size>fonts.length()-at)throw new IllegalArgumentException("font data");
            byte[] data=new byte[size];
            for(int i=0;i<size;i++)data[i]=(byte)fonts.charAt(at++);
            supplied.put(name,data);
        }
        return supplied.isEmpty()?
                new io.github.carstenartur.postscript.PortableTrueType():
                new io.github.carstenartur.postscript.HostFontMap(supplied,memory);
    }
}
