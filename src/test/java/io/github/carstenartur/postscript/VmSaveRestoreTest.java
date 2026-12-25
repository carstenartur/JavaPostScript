package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class VmSaveRestoreTest {
 private final Interpreter i=new Interpreter(10000);
 @Test void dictionary(){assertEquals(List.of(1.0),i.execute("/x 1 def save /x 2 def restore x"));}
 @Test void array(){assertEquals(List.of(1.0),i.execute("/a [1 2] def save a 0 9 put restore a 0 get"));}
 @Test void nested(){assertEquals(List.of(2.0,1.0),i.execute("/x 1 def save /x 2 def save /x 3 def restore x exch restore x"));}
 @Test void graphics(){assertEquals(List.of(2.0),i.execute("2 setlinewidth save 5 setlinewidth restore currentlinewidth"));}
 @Test void invalidRoot(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("save 2 array exch restore"));}
 @Test void invalidToken(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("save dup restore restore"));}
}
