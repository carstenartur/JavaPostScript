package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
class LookupFastPathTest {
    @Test void dynamicScopes(){
        assertEquals(List.of(3.0,9.0,7.0,9.0,3.0),new Interpreter(10000).execute(
            "1 2 add /add {pop pop 9} def 1 2 add 1 dict begin /add {pop pop 7} def 1 2 add end 1 2 add currentdict /add undef 1 2 add"));
    }
    @Test void restoreChanges(){
        assertEquals(List.of(2.0,1.0),new Interpreter(10000).execute("/x 1 def save /s exch def /x 2 def x s restore x"));
    }
}
