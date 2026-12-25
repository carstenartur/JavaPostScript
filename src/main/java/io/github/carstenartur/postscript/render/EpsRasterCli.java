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
        boolean timing=Boolean.getBoolean("postscript.phaseTiming");
        long start=System.nanoTime();
        var interpreter=new Interpreter(1_000_000,new Java2DFontMetrics());
        var reader=new EpsReader(interpreter,1_000_000);
        long initialized=System.nanoTime();
        var bytes=Files.readAllBytes(Path.of(args[0]));
        long read=System.nanoTime();
        var doc=reader.readStreaming(bytes);
        long parsed=System.nanoTime();
        var page=doc.interpret(interpreter);
        long interpreted=System.nanoTime();
        var image=new Java2DRenderer(1,10_000_000).render(page,doc.viewport());
        long rendered=System.nanoTime();
        if(!ImageIO.write(image,"PNG",Path.of(args[1]).toFile()))throw new java.io.IOException("PNG writer unavailable");
        long written=System.nanoTime();
        if(timing)System.err.printf(java.util.Locale.ROOT,"%d\\t%d\\t%d\\t%d\\t%d\\t%d%n",initialized-start,read-initialized,parsed-read,interpreted-parsed,rendered-interpreted,written-rendered);
    }
}
