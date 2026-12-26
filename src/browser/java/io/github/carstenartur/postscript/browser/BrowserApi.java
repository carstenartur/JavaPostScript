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
        return new io.github.carstenartur.postscript.Interpreter(budget,
                new io.github.carstenartur.postscript.PortableTrueType(),1000000,budget,budget,
                new io.github.carstenartur.postscript.PortableJpegDecoder(),null,null,
                new io.github.carstenartur.postscript.PortablePathResolver(),MaskSampling.HONOR_HINT);
    }

    /** One page, opaque white background, binary RGBA bytes in row-major order. */
    @JSExport
    public static String renderRgba(String source,int budget,double width,double height,
                                    int columns,int rows) throws java.io.IOException {
        return renderRgbaBand(source,budget,width,height,columns,rows,0,rows);
    }

    @JSExport
    public static String renderRgbaBand(String source,int budget,double width,double height,
                                        int columns,int rows,int top,int bandHeight) throws java.io.IOException {
        if(budget<=0 || budget>1_000_000 || source.length()>1_000_000 ||
                !(width>0 && width<=20000 && height>0 && height<=20000))
            throw new IllegalArgumentException("browser limits");
        var pages=interpreter(budget).renderPagesStreaming(source);
        if(pages.size()!=1)throw new IllegalArgumentException("Expected one page");
        return io.github.carstenartur.document.raster.RasterPage.rgbaBand(
                new io.github.carstenartur.postscript.render.PostScriptPage(pages.getFirst(),width,height),
                columns,rows,top,bandHeight,null,null);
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
        return PortableSvg.render(source,budget,x,y,width,height,supplied.isEmpty()?
                new io.github.carstenartur.postscript.PortableTrueType():
                new io.github.carstenartur.postscript.HostFontMap(supplied),transform,nearestMask?MaskSampling.NEAREST:MaskSampling.HONOR_HINT);
    }
}
