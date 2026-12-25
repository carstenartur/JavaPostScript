package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class DashTest {
 private final Interpreter i=new Interpreter(100);
 @Test void pattern() {assertEquals(List.of(List.of(2.0,3.0),-1.0),i.executeObjects("[2 3] -1 setdash currentdash"));}
 @Test void restore() {assertEquals(List.of(List.of(2.0),1.0),i.executeObjects("[2] 1 setdash gsave [] 0 setdash grestore currentdash"));}
 @Test void invalid() {for(String s:List.of("[0 0] 0 setdash","[-1 2] 0 setdash")) assertThrows(IllegalArgumentException.class,()->i.executeObjects(s));}
 @Test void drawing() {assertEquals(List.of(2.0,3.0),i.render("[2 3] 1 setdash 0 0 moveto 10 10 lineto stroke").drawings().getFirst().dash());}
}
