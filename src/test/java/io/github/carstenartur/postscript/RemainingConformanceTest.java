package io.github.carstenartur.postscript;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RemainingConformanceTest {
    private final Interpreter i=new Interpreter(100000,new PortableTrueType());
    private static String binary(String hex){return new String(HexFormat.of().parseHex(hex),StandardCharsets.ISO_8859_1);}
    @Test void binaryTokensAndSequences(){
        assertEquals(List.of(42d),i.execute(binary("840000002a")));
        assertEquals(List.of(42d),i.execute("20 "+binary("8816")+" "+binary("9201")));
        assertEquals(List.of(42d),i.execute(binary("8003001f010000000000001401000000000000168300000300000018616464")));
        assertEquals(List.of(1d,-2d),i.execute(binary("952000020001fffe")+" aload pop"));
        assertEquals(List.of(42d),i.execute("<8001000c010000000000002a> token pop exch pop exec"));
        assertThrows(IllegalArgumentException.class,()->i.execute(binary("8001000c0900000100000000")));
        assertThrows(IllegalArgumentException.class,()->i.execute(binary("840000")));
    }
    @Test void extendedSequenceRoundTrip(){
        var fs=new VirtualFileSystem(Map.of(),Set.of("%stdout"),200000);
        var j=new Interpreter(500000,new PortableTrueType(),500000,500000,500000,null,null,fs);
        j.executeObjects("1 setobjectformat [35000 string 35000 string] 0 printobject");
        byte[] bytes=fs.output("%stdout");
        assertEquals(128,bytes[0]&255);assertEquals(0,bytes[1]);
        assertEquals(List.of(35000d),j.execute(new String(bytes,StandardCharsets.ISO_8859_1)+" 0 get length"));
    }
    @Test void verticalAndNotdef(){
        assertDoesNotThrow(()->{
            String vertical=Files.readString(Path.of("browser/vertical-fixture.ps"));
            assertEquals(List.of(0d,-20d),i.execute(vertical+" <00010001> stringwidth"));
            assertEquals(2,i.render(vertical+" 10 18 moveto <00010001> show").drawings().size());
        });
        String base=ExtendedOperatorsTest.cidFont();
        String mapped=base+"/CIDInit /ProcSet findresource begin 10 dict begin begincmap 1 begincodespacerange <10> <20> endcodespacerange 1 beginnotdefrange <10> <20> 1 endnotdefrange endcmap /Local currentdict /CMap defineresource pop end end /Comp /Local [/CID] composefont 10 scalefont setfont ";
        assertEquals(6,i.execute(mapped+"<15> stringwidth").getFirst(),.001);
        String missing=mapped.replace("endcmap","1 begincidchar <15> 99 endcidchar endcmap");
        assertEquals(6,i.execute(missing+"<15> stringwidth").getFirst(),.001);
    }
    @Test void spotsAndIndexed(){
        String spot="[/Separation /Spot /DeviceRGB {1 exch sub 0 0}] setcolorspace .25 setcolor ";
        assertEquals(List.of(.25),i.execute(spot+"currentcolor"));
        var drawing=i.render(spot+"0 0 10 10 rectfill").drawings().getFirst();
        assertEquals(new GraphicsModel.Color(.75,0,0),drawing.color());
        assertEquals(List.of("Spot"),drawing.ink().spot().names());
        var multi=i.render("[/DeviceN [/Red /Green] /DeviceRGB {0}] setcolorspace .2 .3 setcolor 0 0 10 10 rectfill").drawings().getFirst();
        assertEquals(new GraphicsModel.Color(.2,.3,0),multi.color());
        assertEquals(new GraphicsModel.Color(0,1,0),i.render("[/Indexed /DeviceRGB 1 <FF000000FF00>] setcolorspace 1 setcolor 0 0 10 10 rectfill").drawings().getFirst().color());
        assertEquals(0,i.render("[/Separation /None /DeviceGray {}] setcolorspace 0 setcolor 0 0 10 10 rectfill").drawings().size());
    }
    @Test void cidType0AndInheritedMap(){
        String glyph="8bf8880d8b8b15f8888b058bf88805fc888b05090e";
        String map=String.format("0006000b%04x",11+glyph.length()/2);
        String font="/C0 << /CIDFontType 0 /CIDCount 2 /FDBytes 0 /GDBytes 2 /CIDMapOffset 0 /FDArray [<< /Private << /lenIV -1 >> >>] /GlyphData <"+map+"8bf8880d0e"+glyph+"> >> /CIDFont defineresource pop ";
        assertEquals(5,i.execute(font+"/F /Identity-H [/C0] composefont 10 scalefont setfont <0001> stringwidth").getFirst(),.001);
        assertEquals(1,i.render(font+"/F /Identity-H [/C0] composefont 10 scalefont setfont 2 2 moveto <0001> show").drawings().size());
        String inherited=ExtendedOperatorsTest.cidFont()+font+"/CIDInit /ProcSet findresource begin 10 dict begin begincmap /Identity-H usecmap 1 usefont 1 begincidchar <0002> 1 endcidchar endcmap /Local currentdict /CMap defineresource pop end end /Comp /Local [/CID /C0] composefont 10 scalefont setfont ";
        assertEquals(11,i.execute(inherited+"<00010002> stringwidth").getFirst(),.001);
    }
    @Test void customImagesAndPdfSpots(){
        String indexed="[/Indexed /DeviceRGB 1 <FF000000FF00>] setcolorspace ";
        var image=i.render(indexed+"<< /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 1 /Decode [0 1] /ImageMatrix [2 0 0 -1 0 1] /DataSource <40> >> image").drawings().getFirst().raster();
        assertEquals(0xff0000,image.rgb(0,0));assertEquals(0x00ff00,image.rgb(1,0));
        String spot="[/Separation /Spot /DeviceRGB {1 exch sub 0 0}] setcolorspace .25 setcolor ";
        var raster=i.render(spot+"<< /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 8 /Decode [0 1] /ImageMatrix [2 0 0 -1 0 1] /DataSource <00FF> >> image").drawings().getFirst().raster();
        assertEquals(0xff0000,raster.rgb(0,0));assertEquals(0,raster.rgb(1,0));
        String pdf=new String(new io.github.carstenartur.postscript.render.PdfRenderer().render(i.render(spot+"0 0 10 10 rectfill"),new io.github.carstenartur.postscript.render.Viewport(0,0,20,20)),StandardCharsets.ISO_8859_1);
        assertTrue(pdf.contains("/Separation /Spot /DeviceRGB"));assertTrue(pdf.contains("/FunctionType 4"));
        var cie=i.render("[/CIEBasedA << /WhitePoint [.95047 1 1.08883] /MatrixA [.95047 1 1.08883] /RangeLMN [0 2 0 2 0 2] >>] setcolorspace 1 setcolor 0 0 10 10 rectfill").drawings().getFirst().color();
        assertEquals(1,cie.red(),.001);assertEquals(1,cie.green(),.001);assertEquals(1,cie.blue(),.001);
    }
    @Test void subFileAndCache(){
        var result=i.executeObjects("(abcXdef) 0 (X) /SubFileDecode filter 20 string readstring pop");
        assertEquals("abc",result.getFirst().toString());
        var repeated=i.executeObjects("(ababababX) 2 (ab) /SubFileDecode filter 20 string readstring pop");
        assertEquals("abab",repeated.getFirst().toString());
        String path="/p {ucache 0 0 20 20 setbbox 0 0 moveto 10 0 lineto 10 10 lineto closepath} def /p load ufill ";
        assertTrue(i.execute(path+"/CurUPathCache getsystemparam").getFirst()>0);
        assertEquals(List.of(0d),i.execute(path+"1 vmreclaim /CurUPathCache getsystemparam"));
        assertEquals(List.of(true),i.executeObjects("true setshared currentshared"));
    }
}
