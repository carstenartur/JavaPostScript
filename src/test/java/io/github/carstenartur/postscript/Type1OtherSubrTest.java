package io.github.carstenartur.postscript;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;
class Type1OtherSubrTest {
 @Test void hintReplacement(){var g=Type1Outline.decode(HexFormat.of().parseHex("8bf8880d8b8b15ef8c8e0c100c118b050e"),100);assertEquals(new Line(new Point(100,0)),g.path().get(1));}
 @Test void flex(){
    String start="8bf8880d8b8b158b8c0c10";
    String point="958b158b8d0c10";
    String finish="8b8b8b8e8b0c100c110c110c210e";
    var g=Type1Outline.decode(HexFormat.of().parseHex(start+point.repeat(7)+finish),200);
    assertEquals(java.util.List.of(new Move(new Point(0,0)),
        new Curve(new Point(20,0),new Point(30,0),new Point(40,0)),
        new Curve(new Point(50,0),new Point(60,0),new Point(70,0))),g.path());
 }
 @Test void unsupported(){assertThrows(IllegalArgumentException.class,()->Type1Outline.decode(HexFormat.of().parseHex("8b950c10"),100));}
}
