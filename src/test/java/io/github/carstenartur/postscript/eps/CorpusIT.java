package io.github.carstenartur.postscript.eps;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CorpusIT {
    @Test void generatedDocuments() throws Exception {
        Path directory=Path.of("target/corpus");
        var report=new ArrayList<String>();
        report.add("file\tstatus\tdetail");
        int count=0;
        var interpreter=new Interpreter(1_000_000,new io.github.carstenartur.postscript.render.Java2DFontMetrics());
        var reader=new EpsReader(interpreter,1_000_000);
        try(var files=Files.list(directory)) {
            for(var file:files.filter(p->p.toString().endsWith(".eps")).sorted().toList()) {
                count++;
                Files.deleteIfExists(directory.resolve(file.getFileName()+".png"));
                try {
                    if(Files.size(file)>1_000_000) throw new IllegalArgumentException("EPS input limit");
                    byte[] bytes=Files.readAllBytes(file);
                    var streaming=reader.readStreaming(bytes);
                    var page=streaming.interpret(interpreter);
                    if(!file.getFileName().toString().equals("dvips-typesetting.eps")) {
                        var compiled=reader.read(bytes);
                        assertEquals(compiled.interpret(interpreter),page,"Streaming/compiled graphics mismatch: "+file);
                    }
                    var image=new Java2DRenderer(1,10_000_000).render(page,streaming.viewport());
                    if(file.getFileName().toString().equals("matplotlib-lines.eps")){
                        // The three tiny Type 3 glyphs could vanish below the page-wide error threshold.
                        int y=image.getHeight()-8;
                        for(int x:new int[]{98,107,116})assertEquals(0xff000000,image.getRGB(x,y),"Missing PlotMarks ink");
                        for(int x:new int[]{103,112})assertEquals(0xffffffff,image.getRGB(x,y),"Joined PlotMarks glyphs");
                    }
                    javax.imageio.ImageIO.write(image,"png",directory.resolve(file.getFileName()+".png").toFile());
                    report.add(file.getFileName()+"\tRENDERED\t"+page.drawings().size()+" drawings");
                } catch(IllegalArgumentException e) {
                    report.add(file.getFileName()+"\tUNSUPPORTED\t"+String.valueOf(e.getMessage()).replaceAll("[\\r\\n\\t]"," "));
                }
            }
        }
        Files.write(directory.resolve("results.tsv"),report);
        report.forEach(System.out::println);
        assertTrue(report.stream().anyMatch(s->s.startsWith("graphviz-graph.eps\tRENDERED\t")),"Graphviz regression");
        assertTrue(count>=3,"Expected Matplotlib, Gnuplot and Graphviz fixtures");
        assertTrue(report.stream().anyMatch(s->s.startsWith("matplotlib-lines.eps\tRENDERED\t")),"Matplotlib regression");
        assertTrue(report.stream().anyMatch(s->s.startsWith("gnuplot-lines.eps\tRENDERED\t")),"Gnuplot regression");
        if(Boolean.getBoolean("corpus.dvips.required"))
            assertTrue(report.stream().anyMatch(s->s.startsWith("dvips-typesetting.eps\tRENDERED\t")),"dvips regression");
        if(Boolean.getBoolean("corpus.inkscape.required"))
            assertTrue(report.stream().anyMatch(s->s.startsWith("inkscape-shapes.eps\tRENDERED\t")),"Inkscape regression");
        if(Boolean.getBoolean("corpus.strict"))
            assertTrue(report.stream().noneMatch(s->s.contains("\tUNSUPPORTED\t")), "Unsupported corpus documents");
    }
}
