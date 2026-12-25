package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.*;
import org.openjdk.jmh.annotations.*;
import java.util.concurrent.TimeUnit;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations=5,time=1)
@Measurement(iterations=5,time=1)
@Fork(3)
public class InterpreterBenchmark {
    @Param({"100","1000","10000"}) public int iterations;
    private Interpreter interpreter;
    private String numeric, graphics;
    private Interpreter.Program numericProgram, graphicsProgram, arrayCopyProgram, procedureMutationProgram;
    private GraphicsModel.Page page;
    private Type1FontProgram cachedFont,uncachedFont;
    private final Viewport viewport=new Viewport(0,0,100,100);
    private final SvgRenderer svg=new SvgRenderer();
    private final Java2DRenderer raster=new Java2DRenderer(1,10000);

    @Setup public void setup() {
        interpreter=new Interpreter(1_000_000);
        numeric="/inc {1 add} def 0 "+iterations+" {inc} repeat";
        graphics="0 0 moveto "+iterations+" {10 10 lineto} repeat stroke";
        numericProgram=interpreter.compile(numeric);
        graphicsProgram=interpreter.compile(graphics);
        arrayCopyProgram=interpreter.compile("/a "+(iterations+1)+" array def a 0 42 put a 1 a 0 "+iterations+" getinterval putinterval a 1 get");
        if(!interpreter.execute(arrayCopyProgram).equals(java.util.List.of(42.0)))
            throw new IllegalStateException("Incorrect array copy fixture");
        procedureMutationProgram=interpreter.compile("/p {0} def 1 1 "+iterations+" {/p load 0 3 -1 roll put} for p");
        if(!interpreter.execute(procedureMutationProgram).equals(java.util.List.of((double)iterations)))
            throw new IllegalStateException("Incorrect procedure mutation fixture");
        var glyphs=java.util.Map.of("A",java.util.HexFormat.of().parseHex("8bf8880d8b8b15ef8b05efef05090e"));
        cachedFont=new Type1FontProgram(glyphs,java.util.List.of(),-1,1000,true);
        uncachedFont=new Type1FontProgram(glyphs,java.util.List.of(),-1,1000,false);
        if(!cachedFont.glyph("A").equals(uncachedFont.glyph("A")))throw new IllegalStateException("Glyph mismatch");
        page=interpreter.render(graphicsProgram);
        if(!interpreter.execute(numericProgram).equals(java.util.List.of((double)iterations))
                ||page.drawings().getFirst().path().size()!=iterations+1)
            throw new IllegalStateException("Incorrect benchmark fixture");
    }
    @Benchmark public Object executeProcedureMutation() {return interpreter.execute(procedureMutationProgram);}
    @Benchmark public void cachedGlyphs(org.openjdk.jmh.infra.Blackhole bh){for(int i=0;i<iterations;i++)bh.consume(cachedFont.glyph("A"));}
    @Benchmark public void uncachedGlyphs(org.openjdk.jmh.infra.Blackhole bh){for(int i=0;i<iterations;i++)bh.consume(uncachedFont.glyph("A"));}
    @Benchmark public Object executeArrayCopy() {return interpreter.execute(arrayCopyProgram);}
    @Benchmark public Object compileNumeric() {return interpreter.compile(numeric);}
    @Benchmark public Object executeNumeric() {return interpreter.execute(numericProgram);}
    @Benchmark public Object endToEndNumeric() {return interpreter.execute(numeric);}
    @Benchmark public Object interpretGraphics() {return interpreter.render(graphicsProgram);}
    @Benchmark public Object renderSvg() {return svg.render(page,viewport);}
    @Benchmark public Object renderRaster() {return raster.render(page,viewport);}
}
