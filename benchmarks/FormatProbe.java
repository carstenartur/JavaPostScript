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

    private record Surface(java.awt.image.BufferedImage image,GraphicsModel.Page page,Viewport viewport,
                           long interpretation,long rendering){}

    private Surface render(String line)throws Exception{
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
        return new Surface(image,page,v,a-t,b-a);
    }

    /** Compare two profiles on the exact same surface. Verify outside timed intervals. */
    public String profiles(String line,boolean reverse)throws Exception{
        var sample=render(line);
        var image=sample.image();
        String name=line.split("\t")[0];
        if(image==null)return name+" -";
        var first=PngOutput.Profile.FAST;
        var second=PngOutput.Profile.valueOf("SPARSE");
        long[] times=new long[2],sizes=new long[2];
        String hash=null;
        for(int i=0;i<2;i++){
            int index=reverse?1-i:i;
            long start=now();
            PngOutput.write(image,png,index==0?first:second);
            times[index]=now()-start;
            sizes[index]=Files.size(png);
            if(index==0)hash=hash(Files.readAllBytes(png));
            else verify(image);
        }
        return name+" "+sample.interpretation()+" "+sample.rendering()+" "+times[0]+" "+times[1]
                +" "+sizes[0]+" "+sizes[1]+" "+hash;
    }

    private void verify(java.awt.image.BufferedImage image)throws Exception{
        var decoded=javax.imageio.ImageIO.read(png.toFile());
        int w=image.getWidth(),h=image.getHeight();
        if(decoded==null||w!=decoded.getWidth()||h!=decoded.getHeight())throw new AssertionError("PNG dimensions");
        int[] a=new int[w],b=new int[w];
        for(int y=0;y<h;y++){
            image.getRGB(0,y,w,1,a,0,w);
            decoded.getRGB(0,y,w,1,b,0,w);
            if(!java.util.Arrays.equals(a,b))throw new AssertionError("PNG row "+y);
        }
    }

    public String measure(String line)throws Exception{
        var sample=render(line);
        var image=sample.image();
        var page=sample.page();
        var v=sample.viewport();
        long b=now();
        if(image!=null)PngOutput.write(image,png,PngOutput.Profile.FAST);
        long c=now();
        var rgb=new ByteArrayOutputStream();
        try{renderer.writeRgb(page,v,384,20000000,rgb);}
        catch(IllegalArgumentException ex){System.err.println(line.split("\t")[0]+" rgb "+ex);rgb=null;}
        long d=now();
        byte[] pdf=null;
        try{pdf=new PdfRenderer().render(page,v);}
        catch(IllegalArgumentException ex){System.err.println(line.split("\t")[0]+" pdf "+ex);}
        long e=now();
        String svg=null;
        try{svg=new SvgRenderer().render(page,v);}
        catch(IllegalArgumentException ex){System.err.println(line.split("\t")[0]+" svg "+ex);}
        long f=now();
        return line.split("\t")[0]+" "+sample.interpretation()+" "+sample.rendering()+" "+(c-b)+" "+(d-c)+" "+(e-d)+" "+(f-e)+" "
                +(image==null?"-":hash(Files.readAllBytes(png)))+" "+(rgb==null?"-":hash(rgb.toByteArray()))+" "
                +(pdf==null?"-":hash(pdf))+" "+(svg==null?"-":hash(svg.getBytes(StandardCharsets.UTF_8)));
    }
}
