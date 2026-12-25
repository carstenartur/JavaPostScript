package io.github.carstenartur.postscript;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;
class Type1FontProgramTest {
 private byte[] bytes(String s){return HexFormat.of().parseHex(s);}
 @Test void encrypted(){var f=new Type1FontProgram(Map.of("A",bytes("10bf317079c82f0680")),List.of(),4,100);assertEquals(new Point(500,0),f.glyph("A").advance());}
 @Test void plaintext(){var data=bytes("8bf8880d0e");var f=new Type1FontProgram(Map.of(".notdef",data),List.of(),-1,100);data[0]=0;assertEquals(new Point(500,0),f.glyph("unknown").advance());}
 @Test void limit(){assertThrows(IllegalArgumentException.class,()->new Type1FontProgram(Map.of("A",bytes("8bf8880d0e")),List.of(),-1,4));}
 @Test void missing(){var f=new Type1FontProgram(Map.of(),List.of(),-1,100);assertThrows(IllegalArgumentException.class,()->f.glyph("A"));}
}
