package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ReadStringTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void raw(){var r=i.executeStreaming("currentfile 3 string readstring ABC 42");assertEquals("ABC",r.get(0).toString());assertEquals(List.of(true,42.0),r.subList(1,3));}
 @Test void hex(){var r=i.executeStreaming("currentfile 2 string readhexstring 41 42 7");assertEquals("AB",r.get(0).toString());assertEquals(List.of(true,7.0),r.subList(1,3));}
 @Test void shortRead(){var r=i.executeStreaming("currentfile 5 string readstring AB");assertEquals("AB",r.get(0).toString());assertEquals(false,r.get(1));}
 @Test void empty(){
     assertThrows(IllegalArgumentException.class,()->i.executeStreaming("currentfile 0 string readstring 42"));
     var r=i.executeStreaming("currentfile 0 string readhexstring 42");assertEquals("",r.get(0).toString());assertEquals(List.of(true,42.0),r.subList(1,3));}
}
