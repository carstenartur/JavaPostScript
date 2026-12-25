package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class SelectFontTest {
 private final Interpreter i=new Interpreter(1000);
 private static final String FONT="/Demo << /FontType 3 /FontMatrix [1 0 0 1 0 0] >> definefont pop ";
 @Test void scalar() {assertEquals(List.of(12.0),i.execute(FONT+"/Demo 12 selectfont currentfont /FontMatrix get 0 get"));}
 @Test void matrix() {assertEquals(List.of(3.0),i.execute(FONT+"/Demo [2 0 0 3 0 0] selectfont currentfont /FontMatrix get 3 get"));}
 @Test void stringName() {assertEquals(List.of(2.0),i.execute(FONT+"(Demo) 2 selectfont currentfont /FontMatrix get 0 get"));}
 @Test void unknown() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("/Unknown 12 selectfont"));}
}
