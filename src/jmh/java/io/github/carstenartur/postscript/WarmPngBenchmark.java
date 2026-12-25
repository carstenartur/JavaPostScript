package io.github.carstenartur.postscript;
import io.github.carstenartur.postscript.render.EpsRasterCli;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.*;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations=5,time=1)
@Measurement(iterations=5,time=1)
@Fork(3)
public class WarmPngBenchmark {
    @Param({"gnuplot-lines.eps","matplotlib-lines.eps","graphviz-graph.eps","inkscape-shapes.eps","dvips-typesetting.eps"})
    public String document;
    private Path output;
    private String[] args;
    @Setup public void setup() throws Exception {
        output=Files.createTempFile("postscript-warm-",".png");
        args=new String[]{Path.of("target/corpus",document).toString(),output.toString()};
        convert();
        if(javax.imageio.ImageIO.read(output.toFile())==null)throw new IllegalStateException("Invalid PNG");
    }
    @Benchmark public long convert() throws Exception {
        Files.deleteIfExists(output);
        EpsRasterCli.main(args);
        return Files.size(output);
    }
    @TearDown public void cleanup() throws Exception {Files.deleteIfExists(output);}
}
