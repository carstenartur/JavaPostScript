package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.eps.EpsReader;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Standalone streaming EPS to PNG conversion. */
public final class EpsRasterCli {
    private EpsRasterCli(){}
    public static void main(String[] args) throws java.io.IOException {
        if(args.length!=2)throw new IllegalArgumentException("Usage: EpsRasterCli input.eps output.png");
        var interpreter=new Interpreter(1_000_000,new Java2DFontMetrics());
        var reader=new EpsReader(interpreter,1_000_000);
        var doc=reader.readStreaming(Files.readAllBytes(Path.of(args[0])));
        var image=new Java2DRenderer(1,10_000_000).render(doc.interpret(interpreter),doc.viewport());
        if(!ImageIO.write(image,"PNG",Path.of(args[1]).toFile()))throw new java.io.IOException("PNG writer unavailable");
    }
}
