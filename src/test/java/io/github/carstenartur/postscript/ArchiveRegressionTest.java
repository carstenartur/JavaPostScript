package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.PdfRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArchiveRegressionTest {
    private final Interpreter i=new Interpreter(100000,new PortableTrueType());
    @Test void archivalPolicy(){
        var viewport=new Viewport(0,0,20,20);
        var page=i.render("1 2 3 4 rectfill");
        var renderer=PdfRenderer.pdfA2b(ICC_Profile.getInstance(ColorSpace.CS_sRGB).getData());
        var pdf=new String(renderer.render(page,viewport),StandardCharsets.ISO_8859_1);
        for(String marker:List.of("%PDF-1.7","/GTS_PDFA1","/OutputIntents","/ID [","pdfaid:part=\"2\"","pdfaid:conformance=\"B\""))
            assertTrue(pdf.contains(marker),marker);
        var ordinary=new String(new PdfRenderer().render(page,viewport),StandardCharsets.ISO_8859_1);
        assertTrue(ordinary.startsWith("%PDF-1.4"));assertFalse(ordinary.contains("pdfaid:"));
        assertThrows(IllegalArgumentException.class,()->PdfRenderer.pdfA2b(ICC_Profile.getInstance(ColorSpace.CS_GRAY).getData()));
        assertThrows(IllegalArgumentException.class,()->renderer.render(page,new Viewport(0,0,15000,20)));
        var screened=i.render("<< /HalftoneType 3 /Width 1 /Height 1 /Thresholds <80> >> sethalftone 0 0 5 5 rectfill");
        assertThrows(IllegalArgumentException.class,()->renderer.render(screened,viewport));
    }
    @Test void verticalCid(){
        String ps="/C0 << /CIDFontType 0 /CIDCount 1 /FDBytes 0 /GDBytes 1 /FDArray [<< /Private << /lenIV -1 >> >>] /GlyphData <020a8b8b8bfe7c0c070e> >> /CIDFont defineresource pop /F /Identity-V [/C0] composefont 10 scalefont setfont <0000> stringwidth";
        assertEquals(List.of(0d,-10d),i.execute(ps));
    }
    @Test void embeddedBudget(){
        String ps=CompositeAndType42Test.type42()+"(AA) stringwidth pop pop /CurFontCache getsystemparam";
        assertTrue(i.execute(ps).getFirst()>0);
        assertEquals(List.of(0d),i.execute("0 setcachelimit "+ps));
        assertEquals(List.of(0d),i.execute(ps+" pop 1 vmreclaim /CurFontCache getsystemparam"));
    }
    @Test void virtualExecutive(){
        var fs=new VirtualFileSystem(Map.of("%stdin","20 22 add".getBytes(StandardCharsets.US_ASCII)),Set.of("%stdout"),10000);
        var job=new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,null,fs);
        assertEquals(List.of(42d),job.executeObjects("true echo start false echo prompt"));
        assertEquals("PS>20 22 addPS<1>",new String(fs.output("%stdout"),StandardCharsets.US_ASCII));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects("executive"));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects("1 echo"));
    }
    @Test void renderingDictionary(){
        String ps="<< /ColorRenderingType 1 /WhitePoint [1 1 1] /MatrixABC [0 1 0 1 0 0 0 0 1] "+
            "/EncodeABC [{} {dup mul} {}] >> setcolorrendering "+
            "[/CIEBasedABC << /WhitePoint [1 1 1] >>] setcolorspace .5 .3 .2 setcolor 0 0 2 2 rectfill";
        var rgb=i.render(ps).drawings().getFirst().color();
        assertEquals(.3,rgb.red(),.0001);assertEquals(.25,rgb.green(),.0001);assertEquals(.2,rgb.blue(),.0001);
        String table="/RenderTable [2 1 1 [<000000> <ff0000>] 3 {dup mul} {} {}] ";
        var mapped=i.render(ps.replace("/MatrixABC",table+"/MatrixABC")).drawings().getFirst().color();
        assertEquals(.09,mapped.red(),.0001);assertEquals(0,mapped.green(),.0001);
        assertThrows(IllegalArgumentException.class,()->i.render(ps.replace("/MatrixABC","/TransformPQR [] /MatrixABC")));
    }
    @Test void filters(){
        String ps="(34313E>) << /Filter [/ASCIIHexDecode /ASCIIHexDecode] /DecodeParms [null <<>>] >> /ReusableStreamDecode filter ";
        assertEquals(List.of(65d,65d),i.executeObjects(ps+"dup read pop exch dup resetfile read pop"));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects(ps.replace("[null <<>>]","[]")));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects(ps.replace("ASCIIHexDecode","ReusableStreamDecode")));
    }
    private String serialize(String source){
        var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),10000);
        new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,null,files).executeObjects(source+" 0 printobject");
        return new String(files.output("%stdout"),StandardCharsets.ISO_8859_1);
    }
    @Test void sharedObjects(){
        assertEquals(List.of(90d),i.execute(serialize("/s (abc) def [s s]")+" dup 0 get 0 90 put 1 get 0 get"));
        assertEquals(List.of(42d),i.execute(serialize("{add} bind")+" /p exch def /add {sub} def 30 12 p"));
        String cycle=new String(HexFormat.of().parseHex("8001001489000001000000088900000100000008"),StandardCharsets.ISO_8859_1);
        assertEquals(List.of(true),i.executeObjects(cycle+" bind dup 0 get eq"));
    }
}
