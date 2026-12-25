package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class InstructionsTest {
 @Test void mixedConstants() {assertEquals(List.of(1.0,"x",2.0),new Interpreter(100).executeObjects("1 (x) 2"));}
 @Test void nestedExecution() {assertEquals(List.of(8.0),new Interpreter(100).execute("/p {2 2 {2 mul} repeat} def p"));}
 @Test void dynamicLookup() {assertEquals(List.of(7.0),new Interpreter(100).execute("/p {x} def /x 7 def p"));}
 @Test void budget() {assertThrows(IllegalArgumentException.class,()->new Interpreter(10).execute("0 10 {1 add} repeat"));}
 @Test void invalidLoopUnderflow() {
   var error=assertThrows(IllegalArgumentException.class,()->new Interpreter(100).execute("/p {2 {2 mul} repeat} def p"));
   assertEquals("stackunderflow",error.getMessage());
 }
 @Test void literalProcedure() {assertInstanceOf(Interpreter.Procedure.class,new Interpreter(100).executeObjects("{1 2 add}").getFirst());}
}
