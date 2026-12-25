package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class IntervalTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void slice(){assertEquals(List.of(2.0,3.0),i.execute("[1 2 3 4] 1 2 getinterval aload pop"));}
 @Test void alias(){assertEquals(List.of(9.0),i.execute("/a [1 2 3] def a 1 2 getinterval 0 9 put a 1 get"));}
 @Test void overlapRight(){assertEquals(List.of(1.0,1.0,2.0,3.0),i.execute("/a [1 2 3 4] def a 1 a 0 3 getinterval putinterval a aload pop"));}
 @Test void overlapLeft(){assertEquals(List.of(2.0,3.0,4.0,4.0),i.execute("/a [1 2 3 4] def a 0 a 1 3 getinterval putinterval a aload pop"));}
 @Test void empty(){assertEquals(List.of(0.0),i.execute("[1] 1 0 getinterval length"));}
 @Test void string(){assertEquals(List.of(2.0),i.execute("(abcd) 1 2 getinterval length"));}
 @Test void range(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("[1] 1 1 getinterval"));}
 @Test void readonly(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("[1] readonly 0 1 getinterval 0 2 put"));}
}
