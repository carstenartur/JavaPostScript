package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.eps.EpsReader;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.*;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations=5,time=1)
@Measurement(iterations=5,time=1)
@Fork(2)
public class RasterDocumentBenchmark {
    @Param({"16","64","128"})
    public String size;
    private Interpreter interpreter;
    private EpsReader.StreamingDocument document;
    private GraphicsModel.Page page;
    private Java2DRenderer renderer;
    private Path input,output;
    @Setup public void setup() throws Exception {
        interpreter=new Interpreter(150_000_000,new Java2DFontMetrics(),60_000_000,25_000_000,9_000_000);
        input=Path.of("target/raster-scaling",size+".eps");
        output=Files.createTempFile("raster-benchmark-",".png");
        document=new EpsReader(interpreter,60_000_000).readStreaming(Files.readAllBytes(input));
        page=document.interpret(interpreter);
        renderer=new Java2DRenderer(1,10_000_000);
        if(page.drawings().size()!=1||page.drawings().getFirst().raster()==null)
            throw new IllegalStateException("Expected one raster operation");
    }
    @TearDown public void cleanup() throws java.io.IOException {Files.deleteIfExists(output);}
    @Benchmark public long warmPng() throws java.io.IOException {
        var doc=new EpsReader(interpreter,60_000_000).readStreaming(Files.readAllBytes(input));
        var profile=io.github.carstenartur.postscript.render.PngOutput.Profile.valueOf(System.getProperty("postscript.pngProfile","DEFAULT"));
        io.github.carstenartur.postscript.render.PngOutput.write(renderer.render(doc.interpret(interpreter),doc.viewport()),output,profile);
        return Files.size(output);
    }
    @Benchmark public GraphicsModel.Page interpret(){return document.interpret(interpreter);}
    @Benchmark public java.awt.image.BufferedImage raster(){return renderer.render(page,document.viewport());}
    @Benchmark public java.awt.image.BufferedImage endToEnd(){return renderer.render(document.interpret(interpreter),document.viewport());}
}
