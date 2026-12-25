package io.github.carstenartur.postscript;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class Type1GlyphCacheTest {
 @Test void reuse(){var f=new Type1FontProgram(Map.of("A",HexFormat.of().parseHex("8bf8880d0e")),List.of(),-1,100);assertSame(f.glyph("A"),f.glyph("A"));}
 @Test void fallback(){var f=new Type1FontProgram(Map.of(".notdef",HexFormat.of().parseHex("8bf8880d0e")),List.of(),-1,100);assertSame(f.glyph("missing"),f.glyph("other"));}
}
