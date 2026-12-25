package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GraphicsQueryTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void defaults(){assertEquals(List.of(1.0,10.0,0.0,0.0),i.execute("currentlinewidth currentmiterlimit currentlinecap currentlinejoin"));}
 @Test void changed(){assertEquals(List.of(3.0,5.0,2.0,1.0),i.execute("3 setlinewidth 5 setmiterlimit 2 setlinecap 1 setlinejoin currentlinewidth currentmiterlimit currentlinecap currentlinejoin"));}
 @Test void rgb(){assertEquals(List.of(0.25,0.5,0.75),i.execute(".25 .5 .75 setrgbcolor currentrgbcolor"));}
 @Test void gray(){assertEquals(.5,i.execute(".5 setgray currentgray").getFirst(),1e-12);}
 @Test void redGray(){assertEquals(.3,i.execute("1 0 0 setrgbcolor currentgray").getFirst(),1e-12);}
 @Test void restore(){assertEquals(List.of(2.0,0.0,0.0,0.0),i.execute("2 setlinewidth gsave 4 setlinewidth 1 setgray grestore currentlinewidth currentrgbcolor"));}
}
