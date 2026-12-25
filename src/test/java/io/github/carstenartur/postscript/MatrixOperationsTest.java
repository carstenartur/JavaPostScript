package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class MatrixOperationsTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void composition() {assertEquals(List.of(22.0,66.0),i.execute("1 2 [1 0 0 1 10 20] [2 0 0 3 0 0] matrix concatmatrix transform"));}
 @Test void inverse() {var p=i.execute("14 29 [2 0 0 3 10 20] matrix invertmatrix transform");assertEquals(2,p.size());assertEquals(2.0,p.getFirst(),4*Math.ulp(2.0));assertEquals(3.0,p.getLast(),4*Math.ulp(3.0));}
 @Test void alias() {assertEquals(List.of(0.5),i.execute("/m [2 0 0 4 0 0] def m m invertmatrix pop m 0 get"));}
 @Test void translation() {assertEquals(List.of(11.0,22.0),i.execute("1 2 10 20 matrix translate transform"));}
 @Test void scaling() {assertEquals(List.of(2.0,6.0),i.execute("1 2 2 3 matrix scale transform"));}
 @Test void rotation() {var p=i.execute("1 0 90 matrix rotate transform");assertEquals(0,p.getFirst(),1e-12);assertEquals(1,p.getLast(),1e-12);}
 @Test void singular() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("[0 0 0 0 0 0] matrix invertmatrix"));}
 @Test void unchangedCtm() {assertEquals(List.of(1.0,2.0),i.execute("10 20 matrix translate pop 1 2 transform"));}
}
