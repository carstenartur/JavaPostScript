package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class MiterLimitTest {
 @Test void defaultLimit() {assertEquals(10.0,new Interpreter(100).render("0 0 moveto 1 1 lineto stroke").drawings().getFirst().miterLimit());}
 @Test void explicitLimit() {assertEquals(2.0,new Interpreter(100).render("2 setmiterlimit 0 0 moveto 1 1 lineto stroke").drawings().getFirst().miterLimit());}
 @Test void restoreLimit() {assertEquals(3.0,new Interpreter(100).render("3 setmiterlimit gsave 2 setmiterlimit grestore 0 0 moveto 1 1 lineto stroke").drawings().getFirst().miterLimit());}
 @Test void invalidLimit() {assertThrows(IllegalArgumentException.class,()->new Interpreter(100).render("0.5 setmiterlimit"));}
}
