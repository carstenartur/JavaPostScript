package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class FontMetricsTest {
 private final Interpreter i=new Interpreter(1000,(name,text)->new GraphicsModel.Point(text.length()*500,0));
 @Test void width() {assertEquals(List.of(12.0,0.0),i.execute("/Helvetica 12 selectfont (ab) stringwidth"));}
 @Test void rotation() {assertEquals(List.of(0.0,10.0),i.execute("/Helvetica [0 10 -10 0 0 0] selectfont (ab) stringwidth"));}
 @Test void missingProvider() {assertThrows(IllegalArgumentException.class,()->new Interpreter(100).execute("/Helvetica 12 selectfont (a) stringwidth"));}
}
