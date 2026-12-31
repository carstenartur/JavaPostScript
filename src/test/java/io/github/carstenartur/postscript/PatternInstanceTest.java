package io.github.carstenartur.postscript;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PatternInstanceTest {
    private final Interpreter vm=new Interpreter(200_000).withLanguageLevel(LanguageLevel.LEVEL_3);

    @Test void eachMeshPaintStartsAtTheCapturedStreamPosition(){
        var page=vm.render("""
                /s <AA 00000000 00FF0040 0000FFFF> /ReusableStreamDecode filter def
                s 1 setfileposition
                << /PatternType 2 /Shading <<
                  /ShadingType 4 /ColorSpace /DeviceGray /DataSource s
                  /BitsPerCoordinate 8 /BitsPerComponent 8 /BitsPerFlag 8
                  /Decode [0 40 0 40 0 1]
                >> >> matrix makepattern setpattern
                s 0 setfileposition
                0 0 10 10 rectfill 10 0 10 10 rectfill
                """);
        assertEquals(2,page.drawings().size());
        var first=assertInstanceOf(MeshShading.class,page.drawings().getFirst().shading());
        assertEquals(1,first.triangles().size());
        assertEquals(first,page.drawings().getLast().shading());
    }

    @Test void tileUsesCreationLineWidthAndRestoresCallerWidth(){
        var page=vm.render("""
                2 setlinewidth
                << /PatternType 1 /PaintType 1 /TilingType 1 /BBox [0 0 12 12]
                   /XStep 12 /YStep 12 /PaintProc {pop 2 3 moveto 10 3 lineto stroke}
                >> matrix makepattern 5 setlinewidth setpattern
                0 0 12 12 rectfill 0 setgray 1 4 moveto 10 4 lineto stroke
                """);
        assertEquals(2,page.drawings().size());
        assertEquals(2,page.drawings().getFirst().lineWidth());
        assertEquals(5,page.drawings().getLast().lineWidth());
    }
}
