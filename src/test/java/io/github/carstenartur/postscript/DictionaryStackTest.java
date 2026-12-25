package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DictionaryStackTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void count(){assertEquals(List.of(3.0,4.0,3.0),i.execute("countdictstack 1 dict begin countdictstack end countdictstack"));}
 @Test void reset(){assertEquals(List.of(3.0,9.0),i.execute("/x 9 def 1 dict begin /x 2 def 1 dict begin cleardictstack countdictstack x"));}
 @Test void order(){assertEquals(List.of(7.0),i.execute("1 dict begin /x 7 def countdictstack array dictstack 3 get /x get"));}
 @Test void length(){assertEquals(List.of(3.0),i.execute("10 array dictstack length"));}
 @Test void alias(){assertEquals(List.of(8.0),i.execute("/a 10 array def a dictstack 2 8 put a 2 get"));}
 @Test void small(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("2 array dictstack"));}
 @Test void readonly(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("3 array readonly dictstack"));}
}
