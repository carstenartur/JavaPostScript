package io.github.carstenartur.postscript.render;

import io.github.carstenartur.document.analysis.Estimate;
import io.github.carstenartur.document.analysis.JobReports;
import io.github.carstenartur.document.analysis.PrintJob;
import io.github.carstenartur.document.analysis.PrintTool;
import io.github.carstenartur.document.analysis.JobComparison;
import io.github.carstenartur.document.analysis.PrintInput;
import io.github.carstenartur.document.spi.PluginCatalog;
import io.github.carstenartur.document.spi.Descriptor;
import java.io.ByteArrayOutputStream;
import io.github.carstenartur.postscript.Interpreter;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static io.github.carstenartur.document.analysis.PrintJob.Appearance.*;
import static org.junit.jupiter.api.Assertions.*;

class PostScriptAnalysisTest {
    private static PrintJob analyze(String input,boolean plates) throws IOException {
        var stream=new ByteArrayInputStream(input.getBytes(StandardCharsets.ISO_8859_1));
        return PostScriptAnalysis.analyze(new Interpreter(1_000_000,new Java2DFontMetrics()),
                stream,100,20,72,plates);
    }

    @Test void visibleMarksAndCopiesAreCountedAfterPainting() throws IOException {
        var job=analyze("""
                1 0 0 setrgbcolor 0 0 50 20 rectfill
                1 setgray 0 0 50 20 rectfill showpage
                0 setgray 0 0 50 20 rectfill showpage
                << /NumCopies 2 >> setpagedevice
                1 0 0 setrgbcolor 10 5 1 1 rectfill showpage
                """,false);
        var pages=job.pages();
        assertEquals(4,pages.size());
        assertEquals(BLANK,pages.get(0).coverage().appearance());
        assertEquals(GRAY,pages.get(1).coverage().appearance());
        assertEquals(.5,pages.get(1).coverage().plates().get("Black"),.001);
        assertEquals(COLOR,pages.get(2).coverage().appearance());
        assertTrue(pages.get(2).findings().stream().anyMatch(f->f.code().equals("TRACE_COLOR")));
        var cost=Estimate.price(job,3,new BigDecimal("0.01"),new BigDecimal("0.07"));
        assertEquals(new BigDecimal("0.45"),cost.cost());
        assertEquals(new BigDecimal("0.09"),cost.grayscaleCost());
        assertEquals(6,cost.color());
    }

    @Test void nativeChannelsAndSpotOverprint() throws IOException {
        var side=analyze(Files.readString(Path.of("benchmarks/plate-overprint.ps")),true).pages().getFirst();
        assertEquals("NATIVE_PLATES",side.coverage().method());
        var plates=side.coverage().plates();
        assertEquals(.6,plates.get("Cyan"),.002);
        assertEquals(.5,plates.get("Varnish"),.002);
        assertEquals(.4,plates.get("Magenta"),.002);
        assertEquals(0,plates.get("Black"));
        assertTrue(JobReports.pageJson(side).contains("\"Varnish\""));
    }

    @Test void reportsAndExitCodesForMixedPlates(@org.junit.jupiter.api.io.TempDir Path dir) throws IOException {
        var input=dir.resolve("mix.ps");
        Files.writeString(input,"1 0 0 0 setcmykcolor 0 0 40 20 rectfill showpage\n"
                +"1 0 0 setrgbcolor 0 0 40 20 rectfill showpage",StandardCharsets.ISO_8859_1);
        var out=new ByteArrayOutputStream();
        assertEquals(1,PrintTool.run(new String[]{"analyze","ps",input.toString(),"--width","100",
                "--height","20","--fail-on-warning","--plates"},out));
        var report=out.toString(StandardCharsets.UTF_8);
        assertTrue(report.contains("NATIVE_PLATES + RGB_ESTIMATE"));
        assertTrue(report.contains("NO_SEPARATION"));
        out.reset();
        assertEquals(0,PrintTool.run(new String[]{"compare","ps",input.toString(),"ps",input.toString(),
                "--width","100","--height","20","--format","csv"},out));
        assertEquals(3,out.toString(StandardCharsets.UTF_8).lines().count());
        assertThrows(IllegalArgumentException.class,()->PrintTool.run(new String[]{"analyze","ps",
                input.toString(),"--mono","-1"},out));
    }

    @Test void serviceEntriesDeclarePostScriptExecution() {
        var catalog = PluginCatalog.discover(getClass().getClassLoader());
        assertThrows(IllegalArgumentException.class, () -> catalog.input("ps"));
        var provider = catalog.input("ps", "default", "postscript", Set.of(Descriptor.Effect.EXECUTE_CODE));
        assertInstanceOf(PostScriptInput.class, provider);
        var descriptor = provider.descriptor();
        assertEquals(PrintInput.require("ps").descriptor(), descriptor);
        assertEquals("postscript", descriptor.id());
        assertEquals(Set.of(Descriptor.Effect.EXECUTE_CODE), descriptor.effects());
        assertEquals("pdf", catalog.output("pdf").descriptor().format());
        assertEquals("svg", catalog.output("svg").descriptor().format());
    }

    @Test void resourceComparisonDetectsOverprintOnWhite() throws IOException {
        var input=PrintInput.require("ps");
        String mark="1 0 0 0 setcmykcolor 0 0 40 20 rectfill showpage";
        var a=input.source(new ByteArrayInputStream(mark.getBytes(StandardCharsets.US_ASCII)),100,20);
        var b=input.source(new ByteArrayInputStream(("true setoverprint "+mark).getBytes(StandardCharsets.US_ASCII)),100,20);
        var options=new JobComparison.Options(72,java.util.List.of(),false,true);
        assertFalse(JobComparison.compare(a,b,options).identical());
    }

    @Test void pageScopedFontsAndPreflight() throws IOException {
        var job=analyze("""
                /GaramondNo8-Reg 12 selectfont 0 5 moveto (Test) show showpage
                << /PageSize [100 200] >> setpagedevice
                0 setlinewidth 1 1 moveto 10 10 lineto stroke showpage
                """,true);
        var text=job.pages().getFirst();
        assertTrue(text.resources().fonts().contains("Times-Roman"));
        assertTrue(text.findings().stream().anyMatch(f->f.code().equals("FONT_SUBSTITUTION")));
        assertEquals("RGB_ESTIMATE",text.coverage().method());
        var path=job.pages().getLast();
        assertTrue(path.resources().fonts().isEmpty());
        assertEquals(200,path.height());
        assertTrue(path.findings().stream().anyMatch(f->f.code().equals("MEDIA_CHANGE")));
        assertTrue(path.findings().stream().anyMatch(f->f.code().equals("HAIRLINE")));
    }
}
