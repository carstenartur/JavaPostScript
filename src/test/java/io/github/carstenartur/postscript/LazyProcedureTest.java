package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class LazyProcedureTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void bound(){assertEquals(List.of(3.0,3.0),i.execute("/p {1 2 add} bind def /add {pop pop 9} def p p"));}
 @Test void restored(){assertEquals(List.of(9.0),i.execute("/p {1 2 add} def save /p load bind pop restore /add {pop pop 9} def p"));}
}
