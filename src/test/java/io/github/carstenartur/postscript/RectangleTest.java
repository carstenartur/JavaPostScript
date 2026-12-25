package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class RectangleTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void fill() {assertEquals(5,i.render("0 0 10 20 rectfill").drawings().getFirst().path().size());}
 @Test void array() {assertEquals(10,i.render("[0 0 10 20 20 20 5 5] rectstroke").drawings().getFirst().path().size());}
 @Test void clip() {assertEquals(5,i.render("0 0 10 20 rectclip 0 0 30 30 rectfill").drawings().getFirst().clip().path().size());}
 @Test void preservePath() {assertEquals(2,i.render("0 0 moveto 1 1 lineto 0 0 10 20 rectfill stroke").drawings().getLast().path().size());}
 @Test void invalid() {assertThrows(IllegalArgumentException.class,()->i.render("[1 2 3] rectfill"));}
}
