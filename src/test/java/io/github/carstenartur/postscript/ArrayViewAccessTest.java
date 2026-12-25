package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ArrayViewAccessTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void nested(){assertEquals(List.of(9.0),i.execute("/a [1 2 3 4] def a 1 3 getinterval 1 1 getinterval 0 9 put a 2 get"));}
 @Test void nestedReadonly(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("[1 2 3] readonly 0 3 getinterval 1 1 getinterval 0 9 put"));}
 @Test void readonlyView(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("[1 2] 0 1 getinterval readonly 0 9 put"));}
 @Test void dictView(){assertEquals(List.of(9.0),i.execute("/a 10 array def a dictstack 1 1 getinterval 0 9 put a 1 get"));}
 @Test void readonlyIntervalWrite(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("[1 2] readonly 0 2 getinterval 0 [9] putinterval"));}
}
