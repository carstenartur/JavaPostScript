package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class MutableStringTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void zero(){assertEquals(List.of(0.0),i.execute("3 string 1 get"));}
 @Test void write(){assertEquals(List.of(255.0),i.execute("2 string dup 1 255 put 1 get"));}
 @Test void length(){assertEquals(List.of(3.0),i.execute("3 string length"));}
 @Test void bytesSurviveRestore(){assertEquals(List.of(65.0),i.execute("/s 1 string def save s 0 65 put restore s 0 get"));}
 @Test void readonly(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("1 string readonly 0 65 put"));}
 @Test void name(){assertEquals(List.of(42.0),i.execute("1 string dup 0 65 put cvn 42 def A"));}
}
