import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.SampledCmykTransform;
import io.github.carstenartur.postscript.render.*;
import java.nio.file.*;
import io.github.carstenartur.postscript.VirtualFileSystem;
import java.util.Map;
import java.util.Set;

/** Standalone bounded renderer for a preflighted corpus. */
public final class RealRaster {
    private static SampledCmykTransform colorTable() throws java.io.IOException {
        String table=System.getProperty("postscript.previewTable");
        if(table==null)return null;
        int bytes=3*21*21*21*21;
        try(var in=Files.newInputStream(Path.of(table))){
            return new SampledCmykTransform(21,in.readNBytes(bytes+1));
        }
    }
    public static void main(String[] args) throws Exception {
        boolean first=Boolean.getBoolean("postscript.firstPage");
        int pages=Integer.getInteger("postscript.maxPages",1);
        if(pages<1||pages>200||first&&pages>1)throw new IllegalArgumentException("page selection");
        var streams=first||pages>1?new VirtualFileSystem(Map.of(),Set.of("%stdout"),1048576):null;
        var coverage=Java2DRenderer.StrokeCoverage.valueOf(System.getProperty("postscript.strokeCoverage","GEOMETRIC"));
        var viewport=new Viewport(Integer.parseInt(args[2]),Integer.parseInt(args[3]),
            Integer.parseInt(args[4]),Integer.parseInt(args[5]));
        double scale=Integer.parseInt(args[6])/72.0;
        var renderer=new Java2DRenderer(scale,20000000,coverage);
        var device=coverage==Java2DRenderer.StrokeCoverage.PREVIEW
                ?new Interpreter.RasterDevice(viewport.x(),viewport.y(),scale,renderer.pixelExtent(viewport.width()),renderer.pixelExtent(viewport.height())):null;
        var interpreter=new Interpreter(Integer.getInteger("postscript.steps",12000000),new Java2DFontMetrics(coverage==Java2DRenderer.StrokeCoverage.PREVIEW),10000000,
            25000000,8000000,new Java2DDctDecoder(),colorTable(),
            streams,new Java2DClipPathResolver(),Interpreter.MaskSampling.HONOR_HINT,device);
        try(var in=Files.newInputStream(Path.of(args[0]))) {
            if(pages>1){
                int[] number={0};
                var surface=new java.awt.image.BufferedImage[1];
                interpreter.renderPagesStreaming(in,page->{
                    if(++number[0]>pages)throw new IllegalArgumentException("page limit");
                    try{
                        surface[0]=renderer.renderInto(page,viewport,surface[0]);
                        PngOutput.write(surface[0],Path.of(args[1]+number[0]+".png"),PngOutput.Profile.FAST);
                    }catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
                });
            }else{
                var page=first?interpreter.renderFirstPageStreaming(in):interpreter.renderStreaming(in);
                PngOutput.write(renderer.render(page,viewport),Path.of(args[1]),PngOutput.Profile.FAST);
            }
        }
    }
}
