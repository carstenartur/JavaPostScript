package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ProcedureArrayTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void get(){assertEquals(List.of(42.0),i.execute("{12 42} 1 get"));}
 @Test void length(){assertEquals(List.of(3.0),i.execute("{1 2 add} length"));}
 @Test void bounds(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("{1} 1 get"));}
 @Test void protectedRead(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("{1} executeonly 0 get"));}
}
