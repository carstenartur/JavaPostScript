package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class StackOperatorsTest {
 private final Interpreter i=new Interpreter(100);
 @Test void index() {assertEquals(List.of(1.0,"x",1.0),i.executeObjects("1 (x) 1 index"));}
 @Test void copy() {assertEquals(List.of(1.0,"x",1.0,"x"),i.executeObjects("1 (x) 2 copy"));}
 @Test void roll() {assertEquals(List.of(3.0,1.0,2.0),i.execute("1 2 3 3 1 roll"));}
 @Test void negativeRoll() {assertEquals(List.of(2.0,3.0,1.0),i.execute("1 2 3 3 -1 roll"));}
 @Test void count() {assertEquals(List.of(1.0,2.0,2.0),i.execute("1 2 count"));}
 @Test void bounds() {for(String s:List.of("0 index","1 copy","2 1 roll","-1 index")) assertThrows(IllegalArgumentException.class,()->i.execute(s));}
}
