package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class StreamingExecutionTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void arithmetic(){same("1 2 add 3 mul");}
 @Test void procedures(){same("/f {dup mul} bind def 4 f 5 f");}
 @Test void composites(){same("/a [1 2 3] def a 1 9 put a aload pop");}
 @Test void control(){same("0 1 1 5 {add} for true {2 mul} if");}
 @Test void graphics(){var s="newpath 0 0 moveto 10 20 lineto stroke";assertEquals(i.render(s),i.renderStreaming(s));}
 @Test void malformed(){assertThrows(IllegalArgumentException.class,()->i.executeStreaming("{1 2"));}
 @Test void bounded(){assertThrows(IllegalArgumentException.class,()->i.executeStreaming("{1 pop} loop"));}
 private void same(String s){assertEquals(i.executeObjects(s),i.executeStreaming(s));}
}
