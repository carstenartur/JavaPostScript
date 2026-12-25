package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class CompositeTest {
 @Test void scope() { assertEquals(List.of(2.0,1.0),new Interpreter(100).execute("/x 1 def 5 dict begin /x 2 def x end x")); }
 @Test void arrayEvaluation() { assertEquals(List.of(3.0),new Interpreter(100).execute("[1 2 add 4] 0 get")); }
 @Test void arrayMutation() { assertEquals(List.of(9.0),new Interpreter(100).execute("2 array dup 0 9 put 0 get")); }
 @Test void dictionaryMutation() { assertEquals(List.of(7.0),new Interpreter(100).execute("2 dict dup /x 7 put /x get")); }
 @Test void dictionaryUnderflow() { assertThrows(IllegalArgumentException.class,()->new Interpreter(100).execute("end")); }
 @Test void arrayBounds() { assertThrows(IllegalArgumentException.class,()->new Interpreter(100).execute("[1] 1 get")); }
 @Test void allocationBudget() { assertThrows(IllegalArgumentException.class,()->new Interpreter(100).execute("90 array pop 90 array")); }
 @Test void loadProcedure() { assertEquals(List.of(3.0),new Interpreter(100).execute("/p {3} def /p load exec")); }
}
