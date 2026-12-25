package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class HsbColorTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void red(){assertEquals(List.of(1.0,0.0,0.0),i.execute("0 1 1 sethsbcolor currentrgbcolor"));}
 @Test void cyan(){assertEquals(List.of(0.0,1.0,1.0),i.execute("0.5 1 1 sethsbcolor currentrgbcolor"));}
 @Test void gray(){assertEquals(List.of(0.4,0.4,0.4),i.execute("0.7 0 0.4 sethsbcolor currentrgbcolor"));}
 @Test void inverse(){assertEquals(List.of(0.5,1.0,1.0),i.execute("0 1 1 setrgbcolor currenthsbcolor"));}
 @Test void wrap(){assertEquals(List.of(1.0,0.0,0.0),i.execute("1 1 1 sethsbcolor currentrgbcolor"));}
 @Test void restore(){assertEquals(List.of(1.0,0.0,0.0),i.execute("0 1 1 sethsbcolor gsave 0.5 1 1 sethsbcolor grestore currentrgbcolor"));}
}
