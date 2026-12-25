package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PageStreamingTest {
    private final Interpreter i=new Interpreter(1000);
    @Test void identicalPagesAndFinalUnshownPage(){
        String ps="0 0 1 1 rectfill showpage showpage 0 0 2 2 rectfill";
        var output=new ArrayList<GraphicsModel.Page>();
        i.renderPagesStreaming(new ByteArrayInputStream(ps.getBytes(StandardCharsets.US_ASCII)),output::add);
        assertEquals(i.renderPages(ps),output);
    }
    @Test void emptyDocumentEmitsOneBlankPage(){
        var output=new ArrayList<GraphicsModel.Page>();
        i.renderPagesStreaming(new ByteArrayInputStream(new byte[0]),output::add);
        assertEquals(1,output.size());assertTrue(output.getFirst().drawings().isEmpty());
    }
    @Test void initAndErase(){
        var page=i.render("0 0 1 1 rectfill erasepage 1 0 0 setrgbcolor 2 2 scale 0 0 1 1 rectclip initgraphics 0 0 1 1 rectfill");
        assertEquals(1,page.drawings().size());var d=page.drawings().getFirst();
        assertEquals(new GraphicsModel.Color(0,0,0),d.color());assertNull(d.clip());assertEquals(GraphicsModel.Matrix.identity(),d.strokeMatrix());
    }
}
