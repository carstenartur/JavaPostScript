package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class ProcedureTest {
 @Test void namedProcedure() { assertEquals(List.of(25.0),new Interpreter(100).execute("/square {dup mul} def 5 square")); }
 @Test void conditional() { assertEquals(List.of(7.0),new Interpreter(100).execute("1 2 lt {7} {8} ifelse")); }
 @Test void repeat() { assertEquals(List.of(6.0),new Interpreter(100).execute("0 3 {2 add} repeat")); }
 @Test void nested() { assertEquals(List.of(4.0),new Interpreter(100).execute("true {true {4} if} if")); }
 @Test void strings() { assertEquals(List.of("hello"),new Interpreter(100).executeObjects("/s (hello) def s")); }
 @Test void recursionLimit() { assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).execute("/r {r} def r")); }
 @Test void emptyLoopLimit() { assertThrows(IllegalArgumentException.class,()->new Interpreter(100).execute("1000 {} repeat")); }
 @Test void freshState() { var i=new Interpreter(100); i.execute("/x 1 def"); assertThrows(IllegalArgumentException.class,()->i.execute("x")); }
}
