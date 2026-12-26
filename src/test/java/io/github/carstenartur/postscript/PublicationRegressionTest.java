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

class PublicationRegressionTest {
    private final Interpreter i=new Interpreter(100000,new PortableTrueType());
    private static String binary(String hex){return new String(HexFormat.of().parseHex(hex),StandardCharsets.ISO_8859_1);}
    private static String cid(String encoding,String data){
        return "/CIDInit /ProcSet findresource begin 12 dict begin /CIDFontName /C def /CIDFontType 0 def /CIDCount 1 def /FDBytes 0 def /GDBytes 1 def "+
            "/FDArray [<< /Private << /lenIV -1 /SubrCount 1 /SubrMapOffset 2 /SDBytes 1 >> >>] def ("+encoding+") 12 StartData\n"+data+
            "\n/F /Identity-H [/C] composefont 10 scalefont setfont <0000> stringwidth";
    }
    @Test void cidData(){
        String hex="0407070c8b0a0e8bf8880d0b";
        assertEquals(List.of(5d,0d),i.executeStreaming(cid("Hex",hex+">")));
        assertEquals(List.of(5d,0d),i.executeStreaming(cid("Binary",binary(hex))));
        assertThrows(IllegalArgumentException.class,()->i.executeStreaming(cid("Hex","040707ff8b0a0e8bf8880d0b>")));
        assertThrows(IllegalArgumentException.class,()->i.executeStreaming(cid("Hex","0407>")));
    }
    @Test void binaryNamesStringsAndCycles(){
        assertEquals(List.of(42d),i.execute("3 /add defineusername 20 22 "+binary("9403")));
        assertEquals(List.of(42d),i.execute(binary("80010014850000080000000832312032206d756c")));
        assertEquals(List.of(42d),i.execute("(21 2 mul) cvx exec"));
        assertEquals(List.of(true,false),i.executeObjects("(abc) dup cvx xcheck exch xcheck"));
        assertThrows(IllegalArgumentException.class,()->i.execute("save 3 /add defineusername restore "+binary("9403")));
        var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),10000);
        var j=new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,null,files);
        j.executeObjects("/a 1 array def a 0 a put a 0 printobject");
        var data=new String(files.output("%stdout"),StandardCharsets.ISO_8859_1);
        assertEquals(List.of(7d),i.execute(data+" dup 0 get 0 7 put 0 get"));
    }
    @Test void reusableStream(){
        assertEquals(List.of(65d,67d,3d,65d),i.executeObjects("/f (414243>) /ASCIIHexDecode filter /ReusableStreamDecode filter def f read pop f 2 setfileposition f read pop f fileposition f resetfile f read pop"));
    }
    @Test void cieTables(){
        String d=" << /WhitePoint [.95047 1 1.08883] /MatrixABC [.95047 0 0 0 1 0 0 0 1.08883] /RangeLMN [0 2 0 2 0 2] /Table ";
        for(String ps:List.of("[/CIEBasedDEF"+d+"[2 1 1 [<000000> <ffffff>]] >>] setcolorspace .5 0 0 setcolor ",
                "[/CIEBasedDEFG"+d+"[1 1 1 2 [[<000000ffffff>]]] >>] setcolorspace 0 0 0 .5 setcolor ")){
            var c=i.render(ps+"0 0 1 1 rectfill").drawings().getFirst().color();
            assertEquals(.73536,c.red(),.001);assertEquals(.73536,c.green(),.001);assertEquals(.73536,c.blue(),.001);
        }
    }
    @Test void stackPrinting(){
        var fs=new VirtualFileSystem(Map.of(),Set.of("%stdout"),10000);
        var j=new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,null,fs);
        assertEquals(List.of(1d,"x"),j.executeObjects("1 (x) stack pstack"));
        assertEquals("x\n1\n(x)\n1\n",new String(fs.output("%stdout"),StandardCharsets.ISO_8859_1));
    }
    @Test void cacheUsage(){
        String f="/F << /FontName /F /FontType 1 /FontMatrix [.001 0 0 .001 0 0] /Encoding [/A] /Private << /lenIV -1 >> /CharStrings << /A <8bf8880d0e> >> >> definefont setfont <00> stringwidth pop pop ";
        assertTrue(i.execute(f+"/CurFontCache getsystemparam").getFirst()>0);
        assertEquals(List.of(0d),i.execute("0 setcachelimit "+f+"/CurFontCache getsystemparam"));
        assertEquals(List.of(0d),i.execute(f+"1 vmreclaim /CurFontCache getsystemparam"));
    }
    @Test void pdfAndInterpolation(){
        String screen="<< /HalftoneType 3 /Width 2 /Height 2 /Thresholds <204080f0> >> sethalftone ";
        var page=i.render(screen+"<< /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 8 /ImageMatrix [2 0 0 -1 0 1] /Decode [0 1] /DataSource <00FF> /Interpolate true >> image");
        assertTrue(page.drawings().getFirst().raster().interpolate());
        String pdf=new String(new PdfRenderer().render(page,new Viewport(0,0,20,20)),StandardCharsets.ISO_8859_1);
        assertTrue(pdf.contains("/HalftoneType 6"));assertTrue(pdf.contains("/Interpolate true"));
        assertThrows(IllegalArgumentException.class,()->i.render(screen.replace("204080f0","20")));
    }
}
