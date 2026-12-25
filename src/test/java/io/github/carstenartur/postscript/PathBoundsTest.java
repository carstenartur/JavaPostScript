package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PathBoundsTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void lines(){assertEquals(List.of(-2.0,1.0,4.0,7.0),i.execute("4 1 moveto -2 7 lineto pathbbox"));}
 @Test void curve(){assertEquals(List.of(0.0,0.0,10.0,20.0),i.execute("0 0 moveto 0 20 10 20 10 0 curveto pathbbox"));}
 @Test void transformed(){assertEquals(List.of(1.0,2.0,3.0,4.0),i.execute("2 3 scale 1 2 moveto 3 4 lineto pathbbox"));}
 @Test void changedMatrix(){assertEquals(List.of(1.0,2.0,3.0,4.0),i.execute("2 4 moveto 6 8 lineto 2 2 scale pathbbox"));}
 @Test void empty(){assertThrows(IllegalArgumentException.class,()->i.execute("pathbbox"));}
 @Test void preservesPath(){assertEquals(List.of(0.0,0.0,2.0,3.0,2.0,3.0),i.execute("0 0 moveto 2 3 lineto pathbbox currentpoint"));}
}
