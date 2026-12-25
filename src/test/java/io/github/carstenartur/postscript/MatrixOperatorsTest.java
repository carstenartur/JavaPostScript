package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class MatrixOperatorsTest {
 private final Interpreter i=new Interpreter(100);
 @Test void identity() {assertEquals(List.of(List.of(1.0,0.0,0.0,1.0,0.0,0.0)),i.executeObjects("matrix"));}
 @Test void current() {assertEquals(List.of(4.0),i.execute("4 5 translate matrix currentmatrix 4 get"));}
 @Test void reset() {assertEquals(List.of(0.0),i.execute("4 5 translate matrix defaultmatrix setmatrix matrix currentmatrix 4 get"));}
 @Test void concat() {assertEquals(List.of(2.0),i.execute("[2 0 0 3 0 0] concat matrix currentmatrix 0 get"));}
 @Test void invalid() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("[1 2] setmatrix"));}
}
