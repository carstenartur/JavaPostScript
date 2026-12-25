package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import static org.junit.jupiter.api.Assertions.*;

@ResourceLock("java.lang.System.properties")
class NameCacheTest {
    @Test void mutationAndScopeEquivalence(){
        String key="postscript.nameCache";
        String old=System.getProperty(key);
        try {
            for(String source:List.of(
                "/x 1 def x /x 2 def x",
                "/x 1 def x currentdict /x undef /x 3 def x",
                "/x 1 def x 5 dict begin /x 2 def x end x",
                "/x 1 def x 5 dict begin /x 2 def x cleardictstack x",
                "/x 1 def x userdict /x 4 put x",
                "/x 1 def x /x 5 store x",
                "/x 1 def x save /s exch def /x 2 def x s restore x",
                "/p {2 3 add} def p /add {mul} def p",
                "/p {2 3 add} bind def p /add {mul} def p")){
                System.setProperty(key,"false");
                var expected=new Interpreter(1000).executeStreaming(source);
                System.setProperty(key,"true");
                assertEquals(expected,new Interpreter(1000).executeStreaming(source),source);
            }
        } finally {
            if(old==null)System.clearProperty(key);else System.setProperty(key,old);
        }
    }
}
