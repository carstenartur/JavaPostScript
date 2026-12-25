package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class ControlLoopsTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void ascending() {assertEquals(List.of(6.0),i.execute("0 1 1 3 {add} for"));}
 @Test void descending() {assertEquals(List.of(3.0,2.0,1.0),i.execute("3 -1 1 {} for"));}
 @Test void array() {assertEquals(List.of(6.0),i.execute("0 [1 2 3] {add} forall"));}
 @Test void exit() {assertEquals(List.of(1.0,2.0),i.execute("{1 exit 3} loop 2"));}
 @Test void nested() {assertEquals(List.of(1.0,1.0),i.execute("2 {{exit} loop 1} repeat"));}
 @Test void budget() {assertThrows(IllegalArgumentException.class,()->i.execute("{} loop"));}
 @Test void invalidExit() {assertThrows(IllegalArgumentException.class,()->i.execute("exit"));}
}
