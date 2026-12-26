import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.render.*;
import java.nio.file.*;

/** Standalone bounded renderer for a preflighted, single-page corpus. */
public final class RealRaster {
    public static void main(String[] args) throws Exception {
        var interpreter=new Interpreter(12000000,new Java2DFontMetrics(),10000000,
            25000000,8000000,new Java2DDctDecoder(),null,
            null,new Java2DClipPathResolver());
        var viewport=new Viewport(Integer.parseInt(args[2]),Integer.parseInt(args[3]),
            Integer.parseInt(args[4]),Integer.parseInt(args[5]));
        var renderer=new Java2DRenderer(Integer.parseInt(args[6])/72.0,20000000);
        try(var in=Files.newInputStream(Path.of(args[0]))) {
            var page=interpreter.renderStreaming(in);
            var image=renderer.render(page,viewport);
            PngOutput.write(image,Path.of(args[1]),PngOutput.Profile.FAST);
        }
    }
}
