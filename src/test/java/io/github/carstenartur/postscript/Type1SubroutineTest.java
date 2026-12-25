package io.github.carstenartur.postscript;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;
class Type1SubroutineTest {
 private byte[] bytes(String s){return HexFormat.of().parseHex(s);}
 @Test void sharedStack(){var g=Type1Outline.decode(bytes("8bf8880d8b8b15ef8b8b0a0e"),List.of(bytes("050b")),100);assertEquals(new Line(new Point(100,0)),g.path().get(1));}
 @Test void division(){var g=Type1Outline.decode(bytes("8bf8880d8b8b159f8d0c0c8b050e"),100);assertEquals(new Line(new Point(10,0)),g.path().get(1));}
 @Test void recursion(){assertThrows(IllegalArgumentException.class,()->Type1Outline.decode(bytes("8b0a"),List.of(bytes("8b0a0b")),1000));}
 @Test void budget(){assertThrows(IllegalArgumentException.class,()->Type1Outline.decode(bytes("8b0a"),List.of(bytes("0b")),2));}
}
