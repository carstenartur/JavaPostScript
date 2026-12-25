package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DictionaryStringKeyTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void get(){assertEquals(List.of(42.0),i.execute("<< /a 42 >> (a) get"));}
 @Test void put(){assertEquals(List.of(42.0),i.execute("1 dict dup (a) 42 put /a get"));}
 @Test void known(){assertEquals(List.of(true),i.executeObjects("<< /a 42 >> (a) known"));}
 @Test void mutableKey(){assertEquals(List.of(42.0),i.execute("<< /a 42 >> 1 string dup 0 97 put get"));}
}
