package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class DictionaryQueriesTest {
 private final Interpreter i=new Interpreter(100);
 @Test void known() {assertEquals(List.of(true,false),i.executeObjects("<< /x 1 >> dup /x known exch /y known"));}
 @Test void where() {assertEquals(List.of(3.0),i.execute("/x 3 def /x where pop /x get"));}
 @Test void absent() {assertEquals(List.of(false),i.executeObjects("/missing where"));}
 @Test void undef() {assertEquals(List.of(false),i.executeObjects("/x 1 def currentdict /x undef currentdict /x known"));}
 @Test void storeOuter() {assertEquals(List.of(2.0),i.execute("/x 1 def 1 dict begin /x 2 store end x"));}
 @Test void storeNew() {assertEquals(List.of(2.0),i.execute("1 dict begin /x 2 store x end"));}
}
