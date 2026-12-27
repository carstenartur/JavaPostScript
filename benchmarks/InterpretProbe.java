import io.github.carstenartur.postscript.*;
import io.github.carstenartur.postscript.render.*;
import java.util.*;
import java.nio.file.*;
import java.lang.management.ManagementFactory;
import java.io.ByteArrayInputStream;

/** Public entry point for the paired loader. Reads are outside the timed section. */
public final class InterpretProbe {
    private final com.sun.management.ThreadMXBean bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
    private final SampledCmykTransform colors;
    private final double scale;
    private final Java2DRenderer renderer;

    public InterpretProbe(Path table,int dpi,Path ignored)throws Exception{
        colors=new SampledCmykTransform(21,Files.readAllBytes(table));
        scale=dpi/72.0;
        renderer=new Java2DRenderer(scale,20000000,Java2DRenderer.StrokeCoverage.PREVIEW);
    }
    public String measure(String line)throws Exception{
        String[] parts=line.split("\t");
        byte[] source=Files.readAllBytes(Path.of(parts[0]));
        var device=new Interpreter.RasterDevice(Integer.parseInt(parts[1]),Integer.parseInt(parts[2]),scale,
            renderer.pixelExtent(Integer.parseInt(parts[3])),renderer.pixelExtent(Integer.parseInt(parts[4])));
        long bytes=bean.getCurrentThreadAllocatedBytes(),cpu=bean.getCurrentThreadCpuTime(),wall=System.nanoTime();
        var interpreter=new Interpreter(120000000,new Java2DFontMetrics(true),10000000,25000000,8000000,new Java2DDctDecoder(),
            colors,new VirtualFileSystem(Map.of(),Set.of("%stdout"),1048576),new Java2DClipPathResolver(),Interpreter.MaskSampling.HONOR_HINT,device);
        var page=interpreter.renderFirstPageStreaming(new ByteArrayInputStream(source));
        wall=System.nanoTime()-wall;
        cpu=bean.getCurrentThreadCpuTime()-cpu;
        bytes=bean.getCurrentThreadAllocatedBytes()-bytes;
        return parts[0]+" "+cpu+" "+wall+" "+bytes+" "+page.drawings().size();
    }
}
