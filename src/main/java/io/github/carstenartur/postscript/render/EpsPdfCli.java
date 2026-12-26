package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.eps.EpsReader;
import java.nio.file.Files;
import java.nio.file.Path;

/** EPS-to-PDF adapter. Bounds are taken from the EPS document. */
public final class EpsPdfCli {
    private EpsPdfCli(){}
    public static void main(String[] args)throws java.io.IOException{
        if(args.length!=2)throw new IllegalArgumentException("Usage: EpsPdfCli input.eps output.pdf");
        Path source=Path.of(args[0]),destination=Path.of(args[1]);
        if(Files.exists(destination)&&Files.isSameFile(source,destination))throw new IllegalArgumentException("input and output must differ");
        var config=PdfArchive.configured();
        int input=Integer.getInteger("postscript.maxInputBytes",1_000_000),steps=Integer.getInteger("postscript.maxSteps",1_000_000);
        int samples=Integer.getInteger("postscript.maxImageSamples",1_000_000),pixels=Integer.getInteger("postscript.maxImagePixels",1_000_000);
        var interpreter=new Interpreter(steps,new Java2DFontMetrics(),input,samples,pixels,new Java2DDctDecoder(),Java2DCmykColorTransform.configured(),null,new Java2DClipPathResolver());
        var doc=new EpsReader(interpreter,input).readStreaming(source);
        var page=doc.interpret(interpreter);
        config.export(destination,out->{var pdf=config.renderer().open(out);pdf.addPage(page,doc.viewport());pdf.finish();});
    }
}
