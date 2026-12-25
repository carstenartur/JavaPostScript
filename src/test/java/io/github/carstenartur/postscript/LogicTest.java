package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class LogicTest {
 private final Interpreter i=new Interpreter(100);
 @Test void comparisons() {assertEquals(List.of(true,true,true),i.executeObjects("1 2 ne 2 2 le 3 2 ge"));}
 @Test void booleans() {assertEquals(List.of(false,true,true,false),i.executeObjects("true false and true false or true false xor true not"));}
 @Test void bits() {assertEquals(List.of(2.0,7.0,5.0,-1.0),i.execute("6 3 and 6 3 or 6 3 xor 0 not"));}
 @Test void shifts() {assertEquals(List.of(8.0,2147483647.0,0.0),i.execute("1 3 bitshift -1 -1 bitshift 1 32 bitshift"));}
 @Test void identity() {assertEquals(List.of(true,false),i.executeObjects("1 dict dup eq 1 dict 1 dict eq"));}
 @Test void mixedTypes() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("true 1 and"));}
}
