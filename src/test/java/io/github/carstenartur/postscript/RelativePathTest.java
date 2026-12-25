package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class RelativePathTest {
 @Test void relativeLine() {assertEquals(List.of(4.0,6.0),new Interpreter(100).execute("1 2 moveto 3 4 rlineto currentpoint"));}
 @Test void changedMatrix() {assertEquals(List.of(3.0,4.0),new Interpreter(100).execute("4 6 moveto 2 2 scale 1 1 rlineto currentpoint"));}
 @Test void relativeMove() {assertEquals(List.of(4.0,6.0),new Interpreter(100).execute("1 2 moveto 3 4 rmoveto currentpoint"));}
 @Test void relativeCurve() {assertEquals(List.of(6.0,8.0),new Interpreter(100).execute("1 2 moveto 1 2 3 4 5 6 rcurveto currentpoint"));}
 @Test void missingPoint() {assertThrows(IllegalArgumentException.class,()->new Interpreter(100).execute("currentpoint"));}
}
