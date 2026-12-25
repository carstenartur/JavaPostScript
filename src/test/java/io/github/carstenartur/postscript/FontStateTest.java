package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class FontStateTest {
 private final Interpreter i=new Interpreter(1000);
 private static final String FONT="/Demo << /FontType 3 /FontMatrix [1 0 0 1 0 0] >> definefont ";
 @Test void scale() {assertEquals(List.of(12.0),i.execute(FONT+"12 scalefont /FontMatrix get 0 get"));}
 @Test void make() {assertEquals(List.of(3.0),i.execute(FONT+"[2 0 0 3 0 0] makefont /FontMatrix get 3 get"));}
 @Test void select() {assertEquals(List.of(12.0),i.execute(FONT+"12 scalefont setfont currentfont /FontMatrix get 0 get"));}
 @Test void restore() {assertEquals(List.of(1.0),i.execute(FONT+"setfont gsave /Demo findfont 12 scalefont setfont grestore currentfont /FontMatrix get 0 get"));}
 @Test void original() {assertEquals(List.of(1.0),i.execute(FONT+"12 scalefont pop /Demo findfont /FontMatrix get 0 get"));}
}
