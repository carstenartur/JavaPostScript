package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.Interpreter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Multi-page PostScript to PDF; uniform page bounds are explicit, not inferred from untrusted input. */
public final class PsPdfCli {
    private PsPdfCli(){}
    public static void main(String[] args)throws java.io.IOException{
        if(args.length!=4)throw new IllegalArgumentException("Usage: PsPdfCli input.ps output.pdf width-points height-points");
        Path source=Path.of(args[0]),destination=Path.of(args[1]);
        if(Files.exists(destination)&&Files.isSameFile(source,destination))throw new IllegalArgumentException("input and output must differ");
        var viewport=new Viewport(0,0,Double.parseDouble(args[2]),Double.parseDouble(args[3]));
        var config=PdfArchive.configured();
        int steps=Integer.getInteger("postscript.maxSteps",1_000_000),input=Integer.getInteger("postscript.maxInputBytes",1_000_000);
        var interpreter=new Interpreter(steps,new Java2DFontMetrics(),input,Integer.getInteger("postscript.maxImageSamples",1_000_000),Integer.getInteger("postscript.maxImagePixels",1_000_000),new Java2DDctDecoder(),Java2DCmykColorTransform.configured(),null,new Java2DClipPathResolver());
        try(var in=Files.newInputStream(source)){
            config.export(destination,out->{
                var pdf=config.renderer().open(out);
                interpreter.renderPagesStreaming(in,page->{try{var size=page.pageSize();pdf.addPage(page,size==null?viewport:new Viewport(0,0,size.width(),size.height()));}catch(java.io.IOException e){throw new UncheckedIOException(e);}});
                pdf.finish();
            });
        }catch(UncheckedIOException e){throw e.getCause();}
    }
}
