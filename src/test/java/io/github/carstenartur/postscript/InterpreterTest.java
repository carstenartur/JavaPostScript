package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class InterpreterTest {
 @Test void arithmetic() { assertEquals(List.of(7.0), new Interpreter(100).execute("10 3 sub")); }
 @Test void stackOrder() { assertEquals(List.of(2.0,1.0), new Interpreter(100).execute("1 2 exch")); }
 @Test void comments() { assertEquals(List.of(3.0), new Interpreter(100).execute("% comment\n1 2 add")); }
 @Test void bounds() { assertThrows(IllegalArgumentException.class, () -> new Interpreter(2).execute("1 2 add")); }
 @Test void unsupported() { assertThrows(IllegalArgumentException.class, () -> new Interpreter(100).execute("file")); }
 @Test void divisionByZero() { assertThrows(IllegalArgumentException.class, () -> new Interpreter(100).execute("1 0 div")); }
}
