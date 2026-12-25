package io.github.carstenartur.postscript;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class StandardTextTest {
 private final Interpreter i=new Interpreter(10000,new Java2DFontMetrics());
 @Test void outlines() {assertFalse(i.render("/Helvetica 12 selectfont 0 0 moveto (Hello) show").drawings().isEmpty());}
 @Test void advance() {double width=i.execute("/Helvetica 12 selectfont (Hello) stringwidth").getFirst();assertEquals(width+2,i.execute("/Helvetica 12 selectfont 2 3 moveto (Hello) show currentpoint").getFirst(),1e-9);}
}
