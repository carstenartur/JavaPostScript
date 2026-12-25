package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class LineStyleTest {
 @Test void styles() {var d=new Interpreter(100).render("1 setlinecap 2 setlinejoin 0 0 moveto 1 1 lineto stroke").drawings().getFirst();assertEquals(1,d.lineCap());assertEquals(2,d.lineJoin());}
 @Test void restore() {var d=new Interpreter(100).render("1 setlinecap 2 setlinejoin gsave 0 setlinecap 0 setlinejoin grestore 0 0 moveto 1 1 lineto stroke").drawings().getFirst();assertEquals(1,d.lineCap());assertEquals(2,d.lineJoin());}
 @Test void invalidCap() {assertThrows(IllegalArgumentException.class,()->new Interpreter(100).render("3 setlinecap"));}
 @Test void invalidJoin() {assertThrows(IllegalArgumentException.class,()->new Interpreter(100).render("1.5 setlinejoin"));}
}
