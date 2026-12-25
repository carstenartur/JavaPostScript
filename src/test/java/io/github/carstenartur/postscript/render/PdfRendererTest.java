package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.Interpreter;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PdfRendererTest {
    private final Viewport viewport=new Viewport(0,0,40,40);
    @Test void crossReferenceOffsetsAndPages() throws Exception {
        var interpreter=new Interpreter(1000);
        var pages=interpreter.renderPages("0 0 10 10 rectfill showpage 10 10 20 20 rectfill showpage");
        var output=new ByteArrayOutputStream();
        var pdf=new PdfRenderer().open(output);
        for(var page:pages)pdf.addPage(page,viewport);
        pdf.finish();
        var data=output.toString(StandardCharsets.ISO_8859_1);
        assertTrue(data.contains("/Count 2 "));
        assertTrue(data.startsWith("%PDF-1.4"));
        int tail=data.lastIndexOf("startxref\n")+10;
        int offset=Integer.parseInt(data.substring(tail,data.indexOf('\n',tail)));
        var lines=data.substring(offset).split("\n");
        assertEquals("xref",lines[0]);
        int count=Integer.parseInt(lines[1].split(" ")[1]);
        for(int id=1;id<count;id++){
            int at=Integer.parseInt(lines[id+2].substring(0,10));
            assertTrue(data.startsWith(id+" 0 obj\n",at),"xref "+id);
        }
        assertThrows(IllegalStateException.class,pdf::finish);
    }
    @Test void limits(){
        var page=new Interpreter(1000).render("0 0 10 10 rectfill");
        assertThrows(IllegalArgumentException.class,()->new PdfRenderer(100,10).render(page,viewport));
        assertThrows(IllegalArgumentException.class,()->new PdfRenderer(100000,5).renderPages(java.util.List.of(page,page),viewport));
    }
}
