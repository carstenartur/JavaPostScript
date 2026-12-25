package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ExecuteOnlyTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void execute(){assertEquals(List.of(42.0),i.execute("{42} executeonly exec"));}
 @Test void access(){assertEquals(List.of(false,false),i.executeObjects("{42} executeonly dup rcheck exch wcheck"));}
 @Test void alias(){assertEquals(List.of(false),i.executeObjects("{42} dup executeonly pop rcheck"));}
 @Test void wrongType(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("42 executeonly"));}
}
