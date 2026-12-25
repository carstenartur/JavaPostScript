package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class NoAccessTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void flags(){assertEquals(List.of(false,false),i.executeObjects("1 array noaccess dup rcheck exch wcheck"));}
 @Test void read(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("[1] noaccess 0 get"));}
 @Test void write(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("1 array noaccess 0 1 put"));}
 @Test void dictionary(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("1 dict noaccess begin"));}
 @Test void execute(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("{1} noaccess exec"));}
}
