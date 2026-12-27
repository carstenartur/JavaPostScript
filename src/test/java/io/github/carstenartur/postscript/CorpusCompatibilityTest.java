package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DDctDecoder;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CorpusCompatibilityTest {
    private final Interpreter vm=new Interpreter(100000,new Java2DFontMetrics(),100000,100000,100000,new Java2DDctDecoder());
    @Test void firstPageDoesNotExecuteTheTrailer(){
        var bytes="0 0 2 2 rectfill showpage 1 0 div".getBytes(StandardCharsets.US_ASCII);
        assertEquals(1,vm.renderFirstPageStreaming(new ByteArrayInputStream(bytes)).drawings().size());
        assertThrows(IllegalArgumentException.class,()->vm.renderStreaming(new ByteArrayInputStream(bytes)));
    }
    @Test void captureAtProcedureConstruction(){
        String program="/n 7 def /f {//n} def /n 3 def f n";
        assertEquals(List.of(7d,3d),vm.execute(program));
        assertEquals(List.of(7d,3d),vm.executeStreaming(program));
        assertEquals(List.of(4d),vm.execute("/f {/start 4 def start} bind def f"));
        assertThrows(IllegalArgumentException.class,()->vm.execute("{//missing}"));
    }
    @Test void decodedCodeAndOuterInput(){
        assertEquals(List.of(7d,9d),vm.executeStreaming("currentfile /ASCIIHexDecode filter cvx exec 33203420616464> 9"));
        assertEquals(List.of(true,false),vm.executeStreaming("(31>) /ASCIIHexDecode filter cvx dup xcheck exch cvlit xcheck"));
        assertEquals(List.of(4d),vm.execute("(!!!!!) /ASCII85Decode filter 8 string readstring pop length"));
        assertThrows(IllegalArgumentException.class,()->vm.execute("<~!!!!!"));
    }
    @Test void numericAndNameKeysAreDistinct(){
        assertEquals(List.of(3d,7d,9d),vm.execute("/d << 1 3 (1) 7 true 9 >> def d 1 get d /1 get d true get"));
        assertEquals(List.of(3d),vm.execute("<< 1 2 >> {add} forall"));
        assertEquals(List.of(2d),vm.execute("<< /a 1 counttomark 4 1 roll cleartomark"));
    }
    @Test void aliasesAndReencoding(){
        assertEquals(List.of(true),vm.executeObjects("/Times findfont /Times-Roman findfont eq"));
        String ps="/Helvetica 12 selectfont (A) stringwidth pop "+
                "/H /Helvetica findfont dup length dict copy dup /FontName (Alias) put "+
                "dup /Encoding 256 array dup 90 /A put put definefont 12 scalefont setfont (Z) stringwidth pop";
        var widths=vm.execute(ps);
        assertEquals(widths.getFirst(),widths.getLast(),.00001);
        assertTrue(vm.execute("/Symbol 12 selectfont (a) stringwidth pop").getFirst()>0);
        assertEquals(List.of(true),vm.executeObjects("version cvr 0 gt"));
    }
    @Test void tableAndScratchTint(){
        String ps="/table [0 0.5 1] def [/Separation /Ink /DeviceGray {1 array dup 0 4 -1 roll put 0 get 2 mul cvi table exch get}] setcolorspace ";
        var page=vm.render(ps+"table 1 1 put .5 setcolor 0 0 5 5 rectfill");
        assertEquals(.5,page.drawings().getFirst().color().red(),.001);
        assertThrows(IllegalArgumentException.class,()->vm.execute("[/Separation /Ink /DeviceGray {33 array pop}] setcolorspace"));
        assertEquals(List.of(.5),vm.execute("[/Indexed [/DeviceGray] 2 {2 div}] setcolorspace 1 setcolor currentgray"));
    }
    @Test void groupFourStripHasOppositePolarities(){
        var host=new Java2DDctDecoder();
        var strip=HexFormat.of().parseHex("36c9a8a0020020");
        assertArrayEquals(new byte[]{15,-1},host.group4(strip,8,2,true));
        var portable=new PortableJpegDecoder();
        for(boolean polarity:new boolean[]{true,false})
            assertArrayEquals(host.group4(strip,8,2,polarity),portable.group4(strip,8,2,polarity));
        assertArrayEquals(new byte[]{-16,0},host.group4(strip,8,2,false));
        assertThrows(IllegalArgumentException.class,()->host.group4(strip,50000,50000,true));
        assertEquals(List.of(15d),vm.executeStreaming("currentfile /ASCIIHexDecode filter << /K -1 /BlackIs1 true /Columns 8 /Rows 2 >> /CCITTFaxDecode filter read 36c9a8a0020020> pop"));
    }
    @Test void shadingPatternClipsAndRestores(){
        String sh="<< /PatternType 2 /Shading << /ShadingType 2 /ColorSpace [/DeviceGray] /Coords [0 0 10 0] /Function << /FunctionType 2 /Domain [0 1] /C0 [0] /C1 [1] /N 1 >> >> >> matrix makepattern setpattern ";
        var page=vm.render(sh+"0 0 5 5 rectfill 0 setgray 8 8 1 1 rectfill");
        assertEquals(2,page.drawings().size());
        assertNotNull(page.drawings().getFirst().clip());
        assertNull(page.drawings().getLast().clip());
    }
    @Test void coverageIsOptIn(){
        var page=vm.render(".5 setlinewidth 0 4 moveto 8 4 lineto stroke");
        var viewport=new Viewport(0,0,8,8);
        var geometric=new Java2DRenderer(1,64).render(page,viewport);
        var preview=new Java2DRenderer(1,64,Java2DRenderer.StrokeCoverage.QUARTER_PIXEL).render(page,viewport);
        assertTrue((geometric.getRGB(3,3)>>>24)<(preview.getRGB(3,3)>>>24));
    }
}
