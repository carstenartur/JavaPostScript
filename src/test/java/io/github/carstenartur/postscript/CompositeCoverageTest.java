package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.PdfRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;

class CompositeCoverageTest {
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType());
    @Test void accentAndAdvance(){
        var hex=HexFormat.of();
        var glyphs=Map.of("A",hex.parseHex("8d9b0d8b8b15958b058b9105818b05090e"),
                "acute",hex.parseHex("8e9b0d8b8b158f8b058b8d05878b05090e"),
                "Aacute",hex.parseHex("8d9b0d8e8f95ccf7560c06"));
        var font=new Type1FontProgram(glyphs,List.of(),-1,1024);
        var glyph=font.glyph("Aacute");
        assertEquals(new Point(16,0),glyph.advance());
        assertEquals(new Move(new Point(2,0)),glyph.path().getFirst());
        assertEquals(new Move(new Point(6,10)),glyph.path().get(5));
        assertSame(glyph,font.glyph("Aacute"));
        var cyclic=new Type1FontProgram(Map.of("A",glyphs.get("Aacute"),"acute",glyphs.get("acute")),List.of(),-1,1024);
        assertThrows(IllegalArgumentException.class,()->cyclic.glyph("A"));
    }
    @Test void packedIntervals(){
        assertEquals(List.of(true,true,true,false),vm.executeObjects("1 2 3 3 packedarray /a exch def "+
                "a a cvx eq a cvx cvlit type /packedarraytype eq "+
                "a 1 2 getinterval a cvx 1 2 getinterval eq a cvx cvlit wcheck"));
        assertThrows(IllegalArgumentException.class,()->vm.execute("true setpacking {1 2} cvlit 0 7 put"));
    }
    @Test void duplicateNamesShareOnlyNameBytes(){
        for(int mode=1;mode<=4;mode++){
            var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),10000);
            var job=new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,null,files);
            job.executeObjects(mode+" setobjectformat [/custom /custom cvx /custom (custom)] 0 printobject");
            var out=files.output("%stdout");
            assertEquals(4+5*8+12,out.length);
            assertEquals(List.of(true,false),vm.executeObjects(new String(out,StandardCharsets.ISO_8859_1)+
                    " /a exch def a 1 get xcheck a 0 get xcheck"));
        }
    }
    @Test void closeSourceIsOptIn(){
        String source="/s (4142>) /ReusableStreamDecode filter def ";
        assertEquals(List.of(true),vm.executeObjects(source+"s /ASCIIHexDecode filter closefile s status"));
        assertEquals(List.of(false),vm.executeObjects(source+"s << /CloseSource true >> /ASCIIHexDecode filter closefile s status"));
        assertEquals(List.of(65d,66d,false),vm.executeObjects(source+
                "/f s << /CloseSource true >> /ASCIIHexDecode filter def f read pop f read pop s status"));
        assertEquals(List.of(false,false),vm.executeObjects(source+
                "/f s << /CloseSource true /EODCount 4 /EODString () >> /SubFileDecode filter def "+
                "f << /CloseSource true >> /ASCIIHexDecode filter closefile f status s status"));
    }
    @Test void nativeSpotStencil(){
        var page=vm.render("[/Separation /Varnish /DeviceGray {1 exch sub}] setcolorspace "+
                ".75 setcolor true setoverprint 20 20 scale 3 2 true [3 0 0 -2 0 2] <a040> imagemask");
        String pdf=new String(new PdfRenderer().render(page,new Viewport(0,0,20,20)),StandardCharsets.ISO_8859_1);
        assertTrue(pdf.contains("/ImageMask true"));
        assertTrue(pdf.contains("/Separation /Varnish"));
        assertTrue(pdf.contains("/op true"));
        assertTrue(pdf.contains("0.75 scn"));
        assertFalse(pdf.contains("/SMask"));
    }
    @Test void coarseInterleavedRows(){
        String ps=AlignedImageTest.PS.replace("Height 2 /BitsPerComponent 1","Height 1 /BitsPerComponent 1")
                .replace("[2 0 0 -2 0 2] /Decode [0 1] /DataSource <4080>","[2 0 0 -1 0 1] /Decode [0 1] /DataSource <40>");
        String rows=ps.replace("InterleaveType 3","InterleaveType 2").replace(" /DataSource <40>","")
                .replace("<004080ff>","<40004080ff>");
        assertEquals(vm.render(ps).drawings().getFirst().raster(),vm.render(rows).drawings().getFirst().raster());
    }
}
