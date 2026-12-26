import io.github.carstenartur.postscript.*;
import io.github.carstenartur.postscript.render.*;
import java.util.Map;
import java.util.Set;
import java.util.HexFormat;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.lang.management.ManagementFactory;

/** One instance per isolated build. Input rows: file, x, y, width, height (TSV). */
public final class FormatProbe {
    private final java.lang.management.ThreadMXBean bean=ManagementFactory.getThreadMXBean();
    private final MessageDigest digest;
    private final SampledCmykTransform table;
    private final Java2DRenderer renderer;
    private final double scale;
    private final Path png;

    public FormatProbe(Path colors,int dpi,Path png) throws Exception {
        if(!bean.isCurrentThreadCpuTimeSupported()||!bean.isThreadCpuTimeEnabled())
            throw new IllegalStateException("Thread CPU time unavailable");
        digest=MessageDigest.getInstance("SHA-256");
        table=new SampledCmykTransform(21,Files.readAllBytes(colors));
        scale=dpi/72.0;
        renderer=new Java2DRenderer(scale,20000000,Java2DRenderer.StrokeCoverage.PREVIEW);
        this.png=png;
    }
    private String hash(byte[] bytes){return HexFormat.of().formatHex(digest.digest(bytes));}
    private long now(){return bean.getCurrentThreadCpuTime();}

    public String measure(String line)throws Exception{
        String[] r=line.split("\t");
        var v=new Viewport(Integer.parseInt(r[1]),Integer.parseInt(r[2]),Integer.parseInt(r[3]),Integer.parseInt(r[4]));
        var device=new Interpreter.RasterDevice(v.x(),v.y(),scale,renderer.pixelExtent(v.width()),renderer.pixelExtent(v.height()));
        var bytes=Files.readAllBytes(Path.of(r[0]));
        long t=now();
        var interpreter=new Interpreter(120000000,new Java2DFontMetrics(true),10000000,25000000,8000000,new Java2DDctDecoder(),
                table,new VirtualFileSystem(Map.of(),Set.of("%stdout"),1048576),new Java2DClipPathResolver(),Interpreter.MaskSampling.HONOR_HINT,device);
        var page=interpreter.renderFirstPageStreaming(new ByteArrayInputStream(bytes));
        long a=now();
        java.awt.image.BufferedImage image=null;
        try{image=renderer.render(page,v);}
        catch(IllegalArgumentException ex){System.err.println(r[0]+" raster "+ex);}
        long b=now();
        if(image!=null)PngOutput.write(image,png,PngOutput.Profile.FAST);
        long c=now();
        var rgb=new ByteArrayOutputStream();
        try{renderer.writeRgb(page,v,384,20000000,rgb);}
        catch(IllegalArgumentException ex){System.err.println(r[0]+" rgb "+ex);rgb=null;}
        long d=now();
        byte[] pdf=null;
        try{pdf=new PdfRenderer().render(page,v);}
        catch(IllegalArgumentException ex){System.err.println(r[0]+" pdf "+ex);}
        long e=now();
        String svg=null;
        try{svg=new SvgRenderer().render(page,v);}
        catch(IllegalArgumentException ex){System.err.println(r[0]+" svg "+ex);}
        long f=now();
        return r[0]+" "+(a-t)+" "+(b-a)+" "+(c-b)+" "+(d-c)+" "+(e-d)+" "+(f-e)+" "
                +(image==null?"-":hash(Files.readAllBytes(png)))+" "+(rgb==null?"-":hash(rgb.toByteArray()))+" "
                +(pdf==null?"-":hash(pdf))+" "+(svg==null?"-":hash(svg.getBytes(StandardCharsets.UTF_8)));
    }
}
