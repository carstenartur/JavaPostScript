package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class MarkTest {
 private final Interpreter i=new Interpreter(100);
 @Test void clear() {assertEquals(List.of(1.0,4.0),i.execute("1 mark 2 3 cleartomark 4"));}
 @Test void count() {assertEquals(List.of(2.0),i.execute("mark 1 2 counttomark 4 1 roll cleartomark"));}
 @Test void nested() {assertEquals(List.of(1.0),i.execute("mark 1 mark 2 cleartomark counttomark 3 1 roll cleartomark"));}
 @Test void missing() {assertThrows(IllegalArgumentException.class,()->i.execute("1 cleartomark"));}
}
