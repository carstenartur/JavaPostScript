package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ClipTest {
 private final Interpreter i=new Interpreter(1000);
 private static final String RECT="0 0 moveto 10 0 lineto 10 10 lineto 0 10 lineto closepath ";
 @Test void clipKeepsPath() {var d=i.render(RECT+"clip fill").drawings().getFirst();assertEquals(d.path(),d.clip().path());}
 @Test void intersection() {var d=i.render(RECT+"clip newpath "+RECT+"eoclip fill").drawings().getFirst();assertTrue(d.clip().evenOdd());assertNotNull(d.clip().parent());}
 @Test void restore() {var d=i.render("gsave "+RECT+"clip grestore "+RECT+"fill").drawings().getFirst();assertNull(d.clip());}
}
