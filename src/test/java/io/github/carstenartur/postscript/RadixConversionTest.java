package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class RadixConversionTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void hex(){assertEquals("FF",i.executeObjects("255 16 8 string cvrs").getFirst().toString());}
 @Test void decimal(){assertEquals("-42",i.executeObjects("-42 10 8 string cvrs").getFirst().toString());}
 @Test void unsigned(){assertEquals("FFFFFFFF",i.executeObjects("-1 16 8 string cvrs").getFirst().toString());}
 @Test void alias(){assertEquals(List.of(70.0),i.execute("/s 8 string def 255 16 s cvrs pop s 0 get"));}
 @Test void invalid(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("255 16 1 string cvrs"));assertThrows(IllegalArgumentException.class,()->i.executeObjects("1 1 8 string cvrs"));}
}
