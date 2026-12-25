package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GlobalModeTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void defaultLocal(){assertEquals(List.of(false),i.executeObjects("currentglobal"));}
 @Test void switching(){assertEquals(List.of(true,false),i.executeObjects("true setglobal currentglobal false setglobal currentglobal"));}
 @Test void localAllocation(){assertEquals(List.of(2.0),i.execute("true setglobal false setglobal 2 array length"));}
 @Test void unsupportedGlobal(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("true setglobal 2 array"));}
}
