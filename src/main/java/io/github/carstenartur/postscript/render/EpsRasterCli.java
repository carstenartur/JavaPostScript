package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.eps.EpsReader;
import java.nio.file.Files;
import java.nio.file.Path;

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
        var interpreter=new Interpreter(steps,new Java2DFontMetrics(),inputLimit,samples,pixels);
        var reader=new EpsReader(interpreter,inputLimit);
        long initialized=System.nanoTime();
        byte[] bytes;
        try(var input=Files.newInputStream(Path.of(args[0]))){
            bytes=input.readNBytes(inputLimit);
            if(input.read()!=-1)throw new IllegalArgumentException("EPS input limit");
        }
        long read=System.nanoTime();
        var doc=reader.readStreaming(bytes);
        long parsed=System.nanoTime();
        var page=doc.interpret(interpreter);
        long interpreted=System.nanoTime();
        var image=new Java2DRenderer(1,10_000_000).render(page,doc.viewport());
        long rendered=System.nanoTime();
        var profile=PngOutput.Profile.valueOf(System.getProperty("postscript.pngProfile","DEFAULT").toUpperCase(java.util.Locale.ROOT));
        PngOutput.write(image,Path.of(args[1]),profile);
        long written=System.nanoTime();
        if(timing)System.err.printf(java.util.Locale.ROOT,"%d\t%d\t%d\t%d\t%d\t%d%n",initialized-start,read-initialized,parsed-read,interpreted-parsed,rendered-interpreted,written-rendered);
    }
}
