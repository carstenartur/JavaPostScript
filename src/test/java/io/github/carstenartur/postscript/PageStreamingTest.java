package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PageStreamingTest {
    private final Interpreter i=new Interpreter(1000);
    private static ByteArrayInputStream stream(String program){
        return new ByteArrayInputStream(program.getBytes(StandardCharsets.US_ASCII));
    }
    @Test void substitutionsFollowTheSelectedFontAcrossPagesAndRestores() throws java.io.IOException {
        String ps = """
                /Fixed 12 selectfont showpage
                0 10 moveto (A) show showpage
                0 10 moveto (B) show showpage
                gsave /Courier 12 selectfont 0 10 moveto (C) show showpage grestore
                0 10 moveto (D) show showpage
                /Fixed findfont 10 scalefont setfont 0 10 moveto (E) show showpage
                """;
        var vm = new Interpreter(100_000, new io.github.carstenartur.postscript.render.Java2DFontMetrics());
        var result = io.github.carstenartur.postscript.render.PostScriptAnalysis.analyze(
                vm, stream(ps), 100, 20, 72, false);
        assertEquals(java.util.List.of(false,true,true,false,true,true),
                result.pages().stream().map(side -> side.findings().stream()
                        .anyMatch(issue -> issue.code().equals("FONT_SUBSTITUTION")
                                && issue.message().equals("Fixed -> Courier"))).toList());
    }
    @Test void cursorCarriesOperandsDefinitionsAndTheImplicitLastPage(){
        String program="/side 3 def 5 showpage 0 0 side side rectfill showpage 1 1 3 3 rectfill showpage 0 0 3 -1 roll 1 rectfill";
        var expected=i.renderPages(program);
        try(var pages=i.openPages(stream(program))){
            assertEquals(expected.getFirst(),pages.advanceTo(1));
            assertThrows(IllegalArgumentException.class,()->pages.advanceTo(1));
            assertEquals(expected.get(2),pages.advanceTo(3));
            assertEquals(expected.get(3),pages.advanceTo(4));
            assertFalse(pages.canAdvance());
            assertThrows(IllegalStateException.class,()->pages.advanceTo(5));
        }
    }
    @Test void cursorPreservesSaveAndDoesNotInterpretInvalidLaterTokens(){
        String program="/n 2 def save /n 3 def showpage restore 0 0 n n rectfill showpage ";
        var expected=i.renderPages(program);
        try(var pages=i.openPages(stream(program+"invalidOperator"))){
            assertEquals(expected.getFirst(),pages.advanceTo(1));
            assertEquals(expected.get(1),pages.advanceTo(2));
            assertThrows(IllegalArgumentException.class,()->pages.advanceTo(3));
            assertFalse(pages.canAdvance());
        }
    }
    @Test void singleTokenWithTwoOutputsClosesCursorWithoutQueuing(){
        String program="2 {0 0 2 2 rectfill showpage} repeat";
        var expected=i.renderPages(program);
        try(var pages=i.openPages(stream(program))){
            assertEquals(expected.getFirst(),pages.advanceTo(1));
            assertFalse(pages.canAdvance());
        }
        try(var pages=i.openPages(stream(program))){
            assertEquals(expected.get(1),pages.advanceTo(2));
            assertThrows(IllegalArgumentException.class,()->pages.advanceTo(3));
        }
    }
    @Test void endProbeDistinguishesErrorsAndAnExplicitLastPage(){
        try(var pages=i.openPages(stream("showpage quit"))){
            assertNotNull(pages.advanceOrNull(1));
            assertNull(pages.advanceOrNull(2));
            assertFalse(pages.canAdvance());
        }
        try(var pages=i.openPages(stream("showpage invalidOperator"))){
            pages.advanceTo(1);
            assertThrows(IllegalArgumentException.class,()->pages.advanceOrNull(2));
            assertFalse(pages.canAdvance());
        }
    }
    @Test void cursorBudgetIsCumulative(){
        var limited=new Interpreter(80);
        try(var pages=limited.openPages(stream("0 0 2 2 rectfill showpage ".repeat(100)))){
            pages.advanceTo(1);
            assertThrows(IllegalArgumentException.class,()->pages.advanceTo(100));
            assertFalse(pages.canAdvance());
        }
    }

    @Test void selectionKeepsDefinitionsAndStopsBeforeAnInvalidTrailer(){
        String job="/size 7 def 0 0 1 1 rectfill showpage 2 3 size size rectfill showpage ";
        var expected=i.renderPages(job);
        var input=new ByteArrayInputStream((job+"undefinedOperator").getBytes(StandardCharsets.US_ASCII));
        assertEquals(expected.get(1),i.renderPageStreaming(input,2));
        assertThrows(IllegalArgumentException.class,()->i.renderPageStreaming(
                new ByteArrayInputStream(job.getBytes(StandardCharsets.US_ASCII)),3));
        assertThrows(IllegalArgumentException.class,()->i.renderPageStreaming(input,0));
    }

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
