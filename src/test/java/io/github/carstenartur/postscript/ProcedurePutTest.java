package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ProcedurePutTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void mutate(){assertEquals(List.of(42.0),i.execute("{1} dup 0 42 put exec"));}
 @Test void alias(){assertEquals(List.of(42.0),i.execute("/p {1} def /p load 0 42 put p"));}
 @Test void protectedWrite(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("{1} readonly 0 42 put"));}
 @Test void bounds(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("{1} 1 42 put"));}
 @Test void restore(){assertEquals(List.of(1.0),i.execute("/p {1} def save /p load 0 42 put restore p"));}
}
