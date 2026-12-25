package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class ProgramTest {
 @Test void reusable() {
   var i=new Interpreter(100);
   var p=i.compile("/a [1] def a 0 2 put a 0 get");
   assertEquals(List.of(2.0),i.execute(p));
   assertEquals(i.execute(p),i.execute(p));
 }
 @Test void dynamicShadowing() {
   var i=new Interpreter(100);
   assertEquals(List.of(9.0,3.0),i.execute(i.compile("/p {1 2 add} def 5 dict begin /add {pop pop 9} def p end p")));
 }
 @Test void lowerBudget() {
   var p=new Interpreter(100).compile("1 2 add");
   assertThrows(IllegalArgumentException.class,()->new Interpreter(2).execute(p));
 }
 @Test void sameGraphics() {
   var i=new Interpreter(100);String s="0 0 moveto 1 1 lineto stroke";
   assertEquals(i.render(s),i.render(i.compile(s)));
 }
 @Test void concurrentReuse() {
   var i=new Interpreter(100);
   var p=i.compile("0 5 {1 add} repeat");
   assertTrue(java.util.stream.IntStream.range(0,100).parallel().allMatch(n->i.execute(p).equals(List.of(5.0))));
 }
}
