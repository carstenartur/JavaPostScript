package io.github.carstenartur.postscript;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;
class Type1OutlineTest {
 private Type1Outline.Glyph decode(String hex){return Type1Outline.decode(HexFormat.of().parseHex(hex),100);}
 @Test void triangle(){var g=decode("8bf8880d8b8b15ef8b05efef05090e");assertEquals(new Point(500,0),g.advance());assertEquals(List.of(new Move(new Point(0,0)),new Line(new Point(100,0)),new Line(new Point(200,100)),new Close()),g.path());}
 @Test void curve(){var g=decode("8bf8880d8b8b15959595959595080e");assertEquals(new Curve(new Point(10,10),new Point(20,20),new Point(30,30)),g.path().get(1));}
 @Test void unsupported(){assertThrows(IllegalArgumentException.class,()->decode("8b0a"));}
 @Test void truncated(){assertThrows(IllegalArgumentException.class,()->decode("8bf8880d"));}
 @Test void stemHintsPreserveAdvance(){
  assertEquals(new Point(500,0),decode("8bf8880d8b8c8d8e8f900c018b8c8d8e8f900c020c000e").advance());
  assertThrows(IllegalArgumentException.class,()->decode("8bf8880d8b8c0c010e"));
 }
}
