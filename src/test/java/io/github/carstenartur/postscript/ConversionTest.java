package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ConversionTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void name(){assertEquals(List.of(42.0),i.execute("(answer) cvn 42 def answer"));}
 @Test void load(){assertEquals(List.of(42.0),i.execute("/answer 42 def (answer) cvn load"));}
 @Test void integer(){assertEquals(List.of(-3.0,4.0),i.execute("-3.9 cvi (4.8) cvi"));}
 @Test void real(){assertEquals(List.of(1.25,100.0),i.execute("(1.25) cvr (1e2) cvr"));}
 @Test void invalid(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("(NaN) cvr"));}
 @Test void overflow(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("2147483648 cvi"));}
}
