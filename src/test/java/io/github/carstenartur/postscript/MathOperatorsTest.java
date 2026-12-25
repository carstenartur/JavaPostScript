package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class MathOperatorsTest {
 private final Interpreter i=new Interpreter(100);
 @Test void powers() {assertEquals(List.of(3.0,8.0,2.0),i.execute("9 sqrt 2 3 exp 100 log"));}
 @Test void trigonometry() {var r=i.execute("90 sin 180 cos -1 0 atan");assertEquals(1,r.get(0),1e-12);assertEquals(-1,r.get(1),1e-12);assertEquals(270,r.get(2),1e-12);}
 @Test void rounding() {assertEquals(List.of(-2.0,-1.0,-1.0,-1.0,2.0),i.execute("-1.5 floor -1.5 ceiling -1.5 round -1.9 truncate -2 abs"));}
 @Test void integerDivision() {assertEquals(List.of(-2.0,-1.0),i.execute("-7 3 idiv -7 3 mod"));}
 @Test void invalidDomain() {for(String s:List.of("-1 sqrt","0 ln","0 0 atan","1 0 idiv")) assertThrows(IllegalArgumentException.class,()->i.execute(s));}
}
