package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ArcTest {
 private final Interpreter i=new Interpreter(1000);
 private void point(String program,double x,double y) {
   var p=i.execute(program+" currentpoint");assertEquals(2,p.size());
   assertEquals(x,p.getFirst(),1e-10);assertEquals(y,p.getLast(),1e-10);
 }
 @Test void quarter(){point("0 0 10 0 90 arc",0,10);}
 @Test void clockwise(){point("0 0 10 0 -90 arcn",0,-10);}
 @Test void wrapped(){point("0 0 10 270 90 arc",0,10);}
 @Test void full(){point("0 0 10 0 360 arc",10,0);}
 @Test void transformed(){point("2 3 scale 1 2 10 0 90 arc",1,12);}
 @Test void negativeRadius(){assertThrows(IllegalArgumentException.class,()->i.execute("0 0 -1 0 90 arc"));}
 @Test void bounded(){assertThrows(IllegalArgumentException.class,()->i.execute("0 0 1 0 1000000 arc"));}
}
