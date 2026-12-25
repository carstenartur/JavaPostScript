package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ArrayStackTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void load() {assertEquals(List.of(1.0,2.0,3.0),i.execute("[1 2 3] aload pop"));}
 @Test void store() {assertEquals(List.of(1.0,2.0,3.0),i.execute("1 2 3 3 array astore aload pop"));}
 @Test void alias() {assertEquals(List.of(7.0),i.execute("/a 1 array def 7 a astore pop a 0 get"));}
 @Test void empty() {assertEquals(List.of(0.0),i.execute("0 array astore aload length"));}
 @Test void readonly() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("1 [0] readonly astore"));}
 @Test void underflow() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("1 2 array astore"));}
 @Test void wrongType() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("1 aload"));}
}
