package io.github.carstenartur.postscript;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;
class Type1OtherSubrTest {
 @Test void hintReplacement(){var g=Type1Outline.decode(HexFormat.of().parseHex("8bf8880d8b8b15ef8c8e0c100c118b050e"),100);assertEquals(new Line(new Point(100,0)),g.path().get(1));}
 @Test void unsupported(){assertThrows(IllegalArgumentException.class,()->Type1Outline.decode(HexFormat.of().parseHex("8b950c10"),100));}
}
