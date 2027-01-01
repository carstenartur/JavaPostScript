package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.eps.EpsReader;
import java.nio.file.Path;

// Adobe EPSF 3.0 §2.1 supplies the bounding box in default user coordinates.
/** Standalone streaming EPS to PNG conversion. */
public final class EpsRasterCli {
    private EpsRasterCli(){}
    private static int positiveLimit(String name,int fallback){
        int value=Integer.parseInt(System.getProperty(name,Integer.toString(fallback)));
        if(value<=0)throw new IllegalArgumentException(name);
        return value;
    }
    public static void main(String[] args) throws java.io.IOException {
        if(args.length!=2)throw new IllegalArgumentException("Usage: EpsRasterCli input.eps output.png");
        boolean timing=Boolean.getBoolean("postscript.phaseTiming");
        long start=System.nanoTime();
        int inputLimit=positiveLimit("postscript.maxInputBytes",1_000_000);
        int steps=positiveLimit("postscript.maxSteps",1_000_000);
        int samples=positiveLimit("postscript.maxImageSamples",1_000_000);
        int pixels=positiveLimit("postscript.maxImagePixels",1_000_000);
        var coverage=Java2DRenderer.StrokeCoverage.valueOf(System.getProperty("postscript.strokeCoverage","GEOMETRIC"));
        var interpreter=new Interpreter(steps,new Java2DFontMetrics(coverage==Java2DRenderer.StrokeCoverage.PREVIEW),inputLimit,samples,pixels,new Java2DDctDecoder(),Java2DCmykColorTransform.configured(),null,new Java2DClipPathResolver());
        var reader=new EpsReader(interpreter,inputLimit);
        long initialized=System.nanoTime();
        Path source=Path.of(args[0]);
        long read=System.nanoTime();
        var doc=reader.readStreaming(source);
        long parsed=System.nanoTime();
        var page=doc.interpret(interpreter);
        long interpreted=System.nanoTime();
        var conversion=Java2DRenderer.ScanConversion.valueOf(System.getProperty("postscript.scanConversion","JAVA2D"));
        var image=new Java2DRenderer(1,10_000_000,coverage,conversion).render(page,doc.viewport());
        long rendered=System.nanoTime();
        var profile=PngOutput.Profile.valueOf(System.getProperty("postscript.pngProfile","DEFAULT").toUpperCase(java.util.Locale.ROOT));
        PngOutput.write(image,Path.of(args[1]),profile);
        long written=System.nanoTime();
        if(timing)System.err.printf(java.util.Locale.ROOT,"%d\t%d\t%d\t%d\t%d\t%d%n",initialized-start,read-initialized,parsed-read,interpreted-parsed,rendered-interpreted,written-rendered);
    }
}
