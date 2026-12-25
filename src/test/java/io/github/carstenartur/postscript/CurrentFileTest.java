package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CurrentFileTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void readByte(){assertEquals(List.of(65.0,true,42.0),i.executeStreaming("currentfile read A 42"));}
 @Test void eof(){assertEquals(List.of(false),i.executeStreaming("currentfile read"));}
 @Test void procedure(){assertEquals(List.of(90.0,true,7.0),i.executeStreaming("/r {currentfile read} def r Z 7"));}
 @Test void type(){assertEquals(List.of(new Interpreter.Name("filetype")),i.executeStreaming("currentfile type"));}
 @Test void compiledRejected(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("currentfile"));}
}
