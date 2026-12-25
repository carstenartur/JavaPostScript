package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class SystemDictionaryTest {
 private final Interpreter i=new Interpreter(100);
 @Test void known() {assertEquals(List.of(true),i.executeObjects("systemdict /add known"));}
 @Test void loadedOperator() {assertEquals(List.of(5.0),i.execute("2 3 /add load exec"));}
 @Test void where() {assertEquals(List.of(true),i.executeObjects("/add where exch pop"));}
 @Test void alias() {assertEquals(List.of(5.0),i.execute("/plus /add load def 2 3 plus"));}
 @Test void protectedSystem() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("systemdict /add 1 put"));}
 @Test void userDictionary() {assertEquals(List.of(3.0),i.execute("userdict /x 3 put x"));}
}
