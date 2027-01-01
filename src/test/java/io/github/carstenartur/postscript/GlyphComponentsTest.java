package io.github.carstenartur.postscript;

import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;

class GlyphComponentsTest {
    private static byte[] bytes(String hex){return HexFormat.of().parseHex(hex);}

    @Test void seacTranslatesCurveControlsAndRetainsParentAdvance(){
        // Parent sidebearing 10, accent sidebearing 5, displacement (-10,100).
        var parts=Map.of("A",bytes("8bef0d8b8b15ef8b05090e"),
                "acute",bytes("908b0d8b8b15958b8b95958b08090e"));
        var result=Type1Outline.decode(bytes("95f8880d9081efccf7560c06"),List.of(),100,parts);
        assertEquals(new Point(500,0),result.advance());
        assertEquals(List.of(new Move(new Point(0,0)),new Line(new Point(100,0)),new Close(),
                new Move(new Point(0,100)),new Curve(new Point(10,100),new Point(10,110),
                new Point(20,110)),new Close()),result.path());
    }

    @Test void nestedComponentsCannotReenterTheParent(){
        byte[] combined=bytes("95f8880d9081efccf7560c06");
        assertThrows(IllegalArgumentException.class,()->Type1Outline.decode(combined,List.of(),100,
                Map.of("A",combined,"acute",bytes("8b8b0d0e"))));
    }
}
