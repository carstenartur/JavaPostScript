package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CoordinateTransformTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void forward() {assertEquals(List.of(14.0,26.0),i.execute("2 2 [2 0 0 3 10 20] transform"));}
 @Test void inverse() {assertEquals(List.of(2.0,2.0),i.execute("14 26 [2 0 0 3 10 20] itransform"));}
 @Test void delta() {assertEquals(List.of(4.0,6.0),i.execute("2 2 [2 0 0 3 10 20] dtransform"));}
 @Test void inverseDelta() {assertEquals(List.of(2.0,2.0),i.execute("4 6 [2 0 0 3 10 20] idtransform"));}
 @Test void currentMatrix() {assertEquals(List.of(14.0,26.0),i.execute("10 20 translate 2 3 scale 2 2 transform"));}
 @Test void singular() {assertThrows(IllegalArgumentException.class,()->i.execute("1 2 [0 0 0 0 0 0] itransform"));}
 @Test void shear() {assertEquals(List.of(2.0,3.0),i.execute("2 3 [1 2 3 7 4 5] transform [1 2 3 7 4 5] itransform"));}
}
