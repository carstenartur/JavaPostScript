package io.github.carstenartur.postscript;

import static org.junit.jupiter.api.Assertions.*;

import io.github.carstenartur.document.DocumentJob;
import io.github.carstenartur.document.pdf.PdfDocument;
import io.github.carstenartur.document.raster.RasterTarget;
import io.github.carstenartur.postscript.render.PostScriptSource;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PortableJobTest {
    @Test void rejectedFontsReleaseTheBudget(){
        var memory=new io.github.carstenartur.document.MemoryBudget(512);
        assertThrows(IllegalStateException.class,()->new HostFontMap(java.util.Map.of("A",new byte[513]),memory));
        assertThrows(IllegalArgumentException.class,()->new HostFontMap(java.util.Map.of("A",new byte[32]),memory));
        assertEquals(0,memory.used());
    }
    private static final String TWO = "/box {0 0 10 10 rectfill} def box showpage box showpage";

    @Test void streamAndTextShareTheSameTargets() throws IOException {
        var input = new ByteArrayInputStream(TWO.getBytes(StandardCharsets.US_ASCII)) {
            @Override public void close() { fail("Borrowed stream closed"); }
        };
        var out = new ByteArrayOutputStream();
        var source = PostScriptSource.stream(new Interpreter(1000),input,72,72);
        assertEquals(2,DocumentJob.run(source,new PdfDocument(out,null),DocumentJob.Limits.DEFAULT).pages());
        assertTrue(out.toString(StandardCharsets.ISO_8859_1).contains("%%EOF"));
        var pages = new ArrayList<Integer>();
        var raster = new RasterTarget(72,null,null,(page,w,h,top,count,data)->{
            assertEquals(72*8,data.length);
            if (top==0) pages.add(page);
            if (top+count==h) assertEquals(0xff000000,data[(count-1)*w]);
        });
        var usage = DocumentJob.run(PostScriptSource.program(new Interpreter(1000),TWO,72,72),
                raster,new DocumentJob.Limits(2,1000,0,72*8*4));
        assertEquals(List.of(1,2),pages);
        assertTrue(usage.operations()>0);
    }

    @Test void outputFailureStopsBeforeTheInvalidTrailer() {
        var source = PostScriptSource.program(new Interpreter(1000),TWO+" invalidOperator",72,72);
        var failure = new IOException("destination");
        assertSame(failure,assertThrows(IOException.class,()->DocumentJob.run(
                source,page->{throw failure;},DocumentJob.Limits.DEFAULT)));
    }

    @Test void independentSvgPerPage()throws IOException {
        var pages=new ArrayList<String>();
        var svg=new io.github.carstenartur.document.svg.SvgTarget((n,s)->{
            assertEquals(pages.size()+1,n);
            pages.add(s);
        });
        DocumentJob.run(PostScriptSource.program(new Interpreter(1000),TWO,72,72),svg,DocumentJob.Limits.DEFAULT);
        assertEquals(2,pages.size());
        for(String s:pages)assertTrue(s.startsWith("<svg ") && s.endsWith("</svg>"));
    }

    @Test void mappedTextFollowsCopyAndErase()throws IOException {
        var pages=new ArrayList<String>();
        var source=PostScriptSource.program(new Interpreter(100000,new io.github.carstenartur.postscript.render.Java2DFontMetrics()),
                "/Helvetica findfont 10 scalefont setfont 1 1 moveto (Hi) show copypage "
                +"(A) show showpage 1 1 moveto (B) show erasepage showpage",72,72);
        DocumentJob.run(source,page->pages.add(page.structure().nodes().stream()
                .map(n->n.text()).collect(java.util.stream.Collectors.joining())),DocumentJob.Limits.DEFAULT);
        assertEquals(List.of("Hi","HiA",""),pages);
    }
}
