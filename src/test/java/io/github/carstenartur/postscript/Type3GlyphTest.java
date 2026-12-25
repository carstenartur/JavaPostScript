package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class Type3GlyphTest {
 private final Interpreter i=new Interpreter(1000);
 private static final String FONT="/Demo << /FontType 3 /FontMatrix [0.1 0 0 0.1 0 0] /BuildGlyph {pop pop 10 0 setcharwidth 0 0 moveto 10 0 lineto 10 10 lineto closepath fill} >> definefont setfont ";
 @Test void advance() {assertEquals(List.of(3.0,4.0),i.execute(FONT+"2 4 moveto /A glyphshow currentpoint"));}
 @Test void drawing() {var d=i.render(FONT+"2 4 moveto /A glyphshow").drawings().getFirst();assertEquals(new GraphicsModel.Move(new GraphicsModel.Point(2,4)),d.path().getFirst());}
 @Test void cacheMetrics() {assertEquals(List.of(3.0,4.0),i.execute(FONT.replace("10 0 setcharwidth","10 0 0 0 10 10 setcachedevice")+"2 4 moveto /A glyphshow currentpoint"));}
 @Test void outsideGlyph() {assertThrows(IllegalArgumentException.class,()->i.execute("1 0 setcharwidth"));}
}
