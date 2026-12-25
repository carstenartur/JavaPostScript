package io.github.carstenartur.postscript;
import io.github.carstenartur.postscript.eps.EpsReader;
import io.github.carstenartur.postscript.render.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.*;
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations=5,time=1)
@Measurement(iterations=5,time=1)
@Fork(3)
public class DocumentBenchmark {
    @Param({"gnuplot-lines.eps","matplotlib-lines.eps","graphviz-graph.eps","inkscape-shapes.eps"}) public String document;
    private Interpreter interpreter;
    private EpsReader reader;
    private byte[] bytes;
    private EpsReader.Document compiled;
    private EpsReader.StreamingDocument streaming;
    private GraphicsModel.Page page;
    private final SvgRenderer svg=new SvgRenderer();
    private final Java2DRenderer raster=new Java2DRenderer(1,10_000_000);
    @Setup public void setup() throws java.io.IOException {
        interpreter=new Interpreter(1_000_000,new Java2DFontMetrics());
        reader=new EpsReader(interpreter,1_000_000);
        bytes=Files.readAllBytes(Path.of("target/corpus",document));
        compiled=reader.read(bytes);
        page=compiled.interpret(interpreter);
        streaming=reader.readStreaming(bytes);
        if(!page.equals(streaming.interpret(interpreter))) throw new IllegalStateException("Streaming graphics mismatch");
        if(page.drawings().isEmpty()) throw new IllegalStateException("Empty benchmark document");
    }
    @Benchmark public Object streamingInterpret() {return streaming.interpret(interpreter);}
    @Benchmark public Object streamingEndToEndRaster() {
        var doc=reader.readStreaming(bytes);
        return raster.render(doc.interpret(interpreter),doc.viewport());
    }
    @Benchmark public Object compile() {return reader.read(bytes);}
    @Benchmark public Object interpret() {return compiled.interpret(interpreter);}
    @Benchmark public Object svg() {return svg.render(page,compiled.viewport());}
    @Benchmark public Object raster() {return raster.render(page,compiled.viewport());}
    @Benchmark public Object endToEndRaster() {
        var doc=reader.read(bytes);
        return raster.render(doc.interpret(interpreter),doc.viewport());
    }
}
