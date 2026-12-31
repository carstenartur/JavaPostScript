package io.github.carstenartur.postscript;

import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.*;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations=5,time=1)
@Measurement(iterations=5,time=1)
@Fork(3)
public class GhostscriptProcessBenchmark {
    @Param({"gnuplot-lines.eps","matplotlib-lines.eps","graphviz-graph.eps","inkscape-shapes.eps","dvips-typesetting.eps"})
    public String document;
    private Path input,output;
    @Setup public void setup() throws Exception {
        input=Path.of("target/corpus",document).toAbsolutePath();
        output=Files.createTempFile("postscript-gs-benchmark-",".png");
        rasterProcess();
        var reference=javax.imageio.ImageIO.read(output.toFile());
        javaRasterProcess();
        var candidate=javax.imageio.ImageIO.read(output.toFile());
        if(reference==null||candidate==null||reference.getWidth()!=candidate.getWidth()||reference.getHeight()!=candidate.getHeight())throw new IllegalStateException("Output dimensions mismatch");
        if(javax.imageio.ImageIO.read(output.toFile())==null)
            throw new IllegalStateException("Invalid Ghostscript output");
    }
    @TearDown public void cleanup() throws java.io.IOException {Files.deleteIfExists(output);}
    @Benchmark public long javaRasterProcess() throws Exception {
        return run(new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),"-Djava.awt.headless=true","-cp",Path.of("target/classes").toAbsolutePath()+java.io.File.pathSeparator+Files.readString(Path.of("target/core.cp")).trim(),"io.github.carstenartur.postscript.render.EpsRasterCli",input.toString(),output.toString()));
    }
    @Benchmark public long rasterProcess() throws Exception {
        return run(new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),
            "-q","-dSAFER","-dBATCH","-dNOPAUSE","-dEPSCrop","-sDEVICE=png16m",
            "-r72","-dGraphicsAlphaBits=4","-dTextAlphaBits=4",
            "-sOutputFile="+output,input.toString()));
    }
    private long run(ProcessBuilder builder) throws Exception {
        Files.deleteIfExists(output);
        var process=builder.redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        if(!process.waitFor(30,TimeUnit.SECONDS)){
            process.destroyForcibly();throw new IllegalStateException("Ghostscript timeout");
        }
        if(process.exitValue()!=0) throw new IllegalStateException("Ghostscript exit "+process.exitValue());
        return Files.size(output);
    }
}
