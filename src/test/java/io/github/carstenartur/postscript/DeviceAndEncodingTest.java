package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.PdfRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DeviceAndEncodingTest {
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType());

    @Test void deviceOffsetsSurviveGraphicsResetAndRestore(){
        String ps="<< /PageOffset [3 4] >> setpagedevice ";
        assertEquals(List.of(3d,-4d,3d,4d),vm.execute(ps+"initgraphics 0 0 transform currentpagedevice /PageOffset get aload pop"));
        assertEquals(List.of(0d,0d),vm.execute("save "+ps+"restore 0 0 transform"));
        assertThrows(IllegalArgumentException.class,()->vm.execute("<< /PageOffset [1] >> setpagedevice"));
    }
    @Test void liveCellsIncludeMutationsThroughExecutableAndLiteralViews(){
        assertEquals(List.of(9d,3d),vm.execute("/p { /p load 5 9 put 2 3 } def p"));
        assertEquals(List.of(7d),vm.execute("/p { 3 4 a 7 /add cvx put 0 } def /a /p load cvlit def p"));
        assertEquals(List.of(8d),vm.execute("/p { a 0 8 put 0 } def /a /p load 4 1 getinterval cvlit def p"));
    }
    @Test void subsVectorHandlesUnsignedCodes(){
        String font=CompositeAndType42Test.stateful(6).replace("/Encoding [0 1]", "/SubsVector <010080> /Encoding [0 1]");
        assertEquals(15,vm.execute(font+"<004100c2> stringwidth").getFirst(),.01);
        assertEquals(15,vm.execute(font.replace("010080","0080")+"<41c2> stringwidth").getFirst(),.01);
        assertEquals(15,vm.execute(font.replace("010080","03ffffff00")+"<00000041ffffff42> stringwidth").getFirst(),.01);
        assertThrows(IllegalArgumentException.class,()->vm.execute(font+"<00> stringwidth"));
        assertThrows(IllegalArgumentException.class,()->vm.execute(font.replace("010080","0180")+"<0041> stringwidth"));
    }
    @Test void indexedSystemNamesAreNotRelocated(){
        for(int mode=1;mode<=4;mode++){
            var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),10000);
            var job=new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,null,files);
            job.executeObjects(mode+" setobjectformat /add 7 printobject {2 3 add} 0 printobject");
            var out=files.output("%stdout");
            assertEquals(255,out[6]&255);
            assertEquals(255,out[7]&255);
            assertEquals(1,BinaryTokens.intAt(new String(out,StandardCharsets.ISO_8859_1),8,4,mode%2==0));
            assertEquals(List.of(5d),vm.execute(new String(out,StandardCharsets.ISO_8859_1)+" exec exch pop"));
        }
    }
    @Test void nativeCmykImagePreservesOverprint(){
        var page=vm.render("true setoverprint 20 20 scale 2 1 8 [2 0 0 -1 0 1] <ff000000000000ff> false 4 colorimage");
        String pdf=new String(new PdfRenderer().render(page,new Viewport(0,0,20,20)),StandardCharsets.ISO_8859_1);
        assertTrue(pdf.contains("/ColorSpace /DeviceCMYK"));
        assertTrue(pdf.contains("/op true"));
    }
    @Test void interleavedMaskRowsShareTheSeparateMaskGrid(){
        String ps=AlignedImageTest.PS.replace("Width 2 /Height 2 /BitsPerComponent 1","Width 4 /Height 4 /BitsPerComponent 1")
                .replace("[2 0 0 -2 0 2] /Decode [0 1] /DataSource <4080>","[4 0 0 -4 0 4] /Decode [0 1] /DataSource <50a030c0>");
        String rows=ps.replace("InterleaveType 3","InterleaveType 2").replace(" /DataSource <50a030c0>","")
                .replace("<004080ff>","<50a0004030c080ff>");
        assertEquals(vm.render(ps).drawings().getFirst().raster(),vm.render(rows).drawings().getFirst().raster());
    }
}
