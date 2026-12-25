package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class StandardFontTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void symbol() {assertEquals(List.of(1.0),i.execute("/Symbol findfont /FontType get"));}
 @Test void identity() {assertEquals(List.of(true),i.executeObjects("/Helvetica findfont /Helvetica findfont eq"));}
 @Test void scale() {assertEquals(0.012,i.execute("/Times-Roman 12 selectfont currentfont /FontMatrix get 0 get").getFirst(),1e-12);}
 @Test void unknown() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("/NotAStandardFont findfont"));}
}
