package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class OperandStackTest {
 @Test void mixed() {
   var s=new OperandStack(100);s.push(2.0);s.push("x");s.exchange();s.duplicate();
   assertEquals(List.of("x",2.0,2.0),s.snapshot());
   assertEquals(2.0,s.popNumber());s.discard();assertEquals("x",s.pop());
 }
 @Test void objectViewsPreserveNumericBits(){
   var s=new OperandStack(32);
   for(double n:new double[]{-129,-128,-1,-0.0,0.0,1,1.25,255,256,1e20,Double.MIN_VALUE,Double.NaN}){
     s.push(n);
     assertEquals(Double.doubleToRawLongBits(n),Double.doubleToRawLongBits((double)s.peek()));
     assertEquals(List.of(n),s.snapshot());
     assertEquals(Double.doubleToRawLongBits(n),Double.doubleToRawLongBits((double)s.pop()));
   }
 }
 @Test void growth() {
   var s=new OperandStack(100);for(int i=0;i<100;i++)s.push((double)i);
   assertThrows(IllegalArgumentException.class,()->s.push(101.0));
   for(int i=99;i>=0;i--)assertEquals((double)i,s.popNumber());
 }
 @Test void typeCheck() {
   var s=new OperandStack(10);s.push("x");
   assertThrows(IllegalArgumentException.class,s::popNumber);
 }
 @Test void clear() {
   var s=new OperandStack(10);s.push("x");s.clear();s.push(3.0);
   assertEquals(List.of(3.0),s.snapshot());
 }
 @Test void numericLoop() {
   assertEquals(List.of(1000.0),new Interpreter(10000).execute("0 1000 {1 add} repeat"));
 }
 @Test void mixedInterpreter() {
   assertEquals(List.of("x",4.0),new Interpreter(100).executeObjects("2 (x) exch dup mul"));
 }
}
