package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.postscript.render.PortableSvg;
import io.github.carstenartur.postscript.Interpreter.MaskSampling;
import org.teavm.jso.JSExport;

/** Same core as the JVM; browser adapter has no filesystem or desktop codec capabilities. */
public final class BrowserApi {
    private BrowserApi(){}
    public static void main(String[] args) {}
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
        for(var page:interpreter.renderPagesStreaming(source))
            pdf.accept(new io.github.carstenartur.postscript.render.PostScriptPage(page,width,height));
        pdf.finish();
        return out.toString(java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    private static io.github.carstenartur.postscript.Interpreter interpreter(int budget) {
        return interpreter(budget,new io.github.carstenartur.postscript.PortableTrueType());
    }

    private static io.github.carstenartur.postscript.Interpreter interpreter(int budget,
            io.github.carstenartur.postscript.FontMetricsProvider provider) {
        return new io.github.carstenartur.postscript.Interpreter(budget,
                provider,1000000,budget,budget,
                new io.github.carstenartur.postscript.PortableJpegDecoder(),null,null,
                new io.github.carstenartur.postscript.PortablePathResolver(),MaskSampling.HONOR_HINT);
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

    @JSExport public static void clearRasterPage(){cached=null;}

    private static io.github.carstenartur.document.Page prepare(String source,int budget,double width,double height)
            throws java.io.IOException {
        if(budget<=0 || budget>1_000_000 || source.length()>1_000_000 ||
                !(width>0 && width<=20000 && height>0 && height<=20000))
            throw new IllegalArgumentException("browser limits");
        if(cached!=null && cached.budget==budget && cached.width==width && cached.height==height
                && source.equals(cached.source))return cached.page;
        cached=null;
        var pages=interpreter(budget,rasterFonts).renderPagesStreaming(source);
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

    @JSExport
    public static String renderSvg(String source,int budget,double x,double y,double width,double height,String fonts,int grid,String samples,boolean nearestMask){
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
        return PortableSvg.render(source,budget,x,y,width,height,fontMap(fonts),transform,nearestMask?MaskSampling.NEAREST:MaskSampling.HONOR_HINT);
    }

    private static io.github.carstenartur.postscript.FontMetricsProvider rasterFonts=
            new io.github.carstenartur.postscript.PortableTrueType();

    /** Install a bounded font set on this worker and invalidate its last page. */
    @JSExport public static void setRasterFonts(String fonts){
        rasterFonts=fontMap(fonts);
        clearRasterPage();
    }

    private static io.github.carstenartur.postscript.FontMetricsProvider fontMap(String fonts){
        if(fonts==null)fonts="";
        if(fonts.length()>4_003_000)throw new IllegalArgumentException("font limits");
        var supplied=new java.util.HashMap<String,byte[]>();
        for(int at=0;at<fonts.length();){
            int end=fonts.indexOf(':',at);
            if(end<=at||end-at>128||supplied.size()>=16)throw new IllegalArgumentException("font name");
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
                new io.github.carstenartur.postscript.HostFontMap(supplied);
    }
}
