package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class HexStringTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void bytes(){assertEquals(List.of("ABC"),i.executeObjects("<414243>"));}
 @Test void whitespace(){assertEquals(List.of("AB"),i.executeObjects("<4 1\n42>"));}
 @Test void oddNibble(){assertEquals(List.of(240.0),i.execute("<f> 0 get"));}
 @Test void empty(){assertEquals(List.of(0.0),i.execute("<> length"));}
 @Test void dictionary(){assertEquals(List.of(65.0),i.execute("<< /a <41> >> /a get 0 get"));}
 @Test void malformed(){assertThrows(IllegalArgumentException.class,()->i.compile("<4z>"));assertThrows(IllegalArgumentException.class,()->i.compile("<41"));}
}
