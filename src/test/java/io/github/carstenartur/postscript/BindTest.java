package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class BindTest {
 @Test void boundOperator() {assertEquals(List.of(5.0),new Interpreter(100).execute("/p {2 3 add} bind def /add {mul} def p"));}
 @Test void shadowedOperator() {assertEquals(List.of(6.0),new Interpreter(100).execute("/add {mul} def /p {2 3 add} bind def p"));}
 @Test void nestedProcedure() {assertEquals(List.of(5.0),new Interpreter(100).execute("/p {true {2 3 add} if} bind def /add {mul} def p"));}
 @Test void dynamicName() {assertEquals(List.of(7.0),new Interpreter(100).execute("/p {x} bind def /x 7 def p"));}
 @Test void reusableProgram() {var i=new Interpreter(100);var p=i.compile("/p {2 3 add} bind def p");assertEquals(i.execute(p),i.execute(p));}
 @Test void aliasesObserveBinding() {assertEquals(List.of(5.0),new Interpreter(100).execute("/p {2 3 add} def /p load bind pop /add {mul} def p"));}
 @Test void executionIsolation() {
   var i=new Interpreter(1000);
   var p=i.compile("/p {2 3 add} def /p load bind pop /add {mul} def p");
   assertEquals(List.of(5.0),i.execute(p));
   assertEquals(List.of(5.0),i.execute(p));
 }
 @Test void wrongType() {assertThrows(IllegalArgumentException.class,()->new Interpreter(100).executeObjects("1 bind"));}
}
