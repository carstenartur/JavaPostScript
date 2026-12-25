package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;
class GraphicsTest {
 @Test void line() {
   var d=new Interpreter(100).render("0 0 moveto 10 20 lineto stroke").drawings().getFirst();
   assertEquals(new Line(new Point(10,20)),d.path().get(1));
   assertEquals(Paint.STROKE,d.paint());
 }
 @Test void transform() {
   var d=new Interpreter(100).render("10 20 translate 2 3 scale 1 1 moveto 2 2 lineto stroke").drawings().getFirst();
   assertEquals(new Move(new Point(12,23)),d.path().getFirst());
 }
 @Test void saveRestore() {
   var d=new Interpreter(100).render("0 0 moveto gsave 1 0 0 setrgbcolor 2 2 lineto fill grestore 3 3 lineto stroke").drawings();
   assertEquals(new Color(1,0,0),d.get(0).color());
   assertEquals(new Color(0,0,0),d.get(1).color());
   assertEquals(new Line(new Point(3,3)),d.get(1).path().get(1));
 }
 @Test void curve() {
   var d=new Interpreter(100).render("0 0 moveto 1 2 3 4 5 6 curveto closepath eofill").drawings().getFirst();
   assertEquals(new Curve(new Point(1,2),new Point(3,4),new Point(5,6)),d.path().get(1));
   assertEquals(Paint.EVEN_ODD_FILL,d.paint());
 }
 @Test void noCurrentPoint() { assertThrows(IllegalArgumentException.class,()->new Interpreter(100).render("1 2 lineto")); }
 @Test void immutablePath() {
   var d=new Interpreter(100).render("0 0 moveto 1 1 lineto stroke").drawings().getFirst();
   assertThrows(UnsupportedOperationException.class,()->d.path().clear());
 }
}
