package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class FontRegistryTest {
 private final Interpreter i=new Interpreter(1000);
 private static final String FONT="/Demo << /FontType 3 /FontMatrix [1 0 0 1 0 0] >> definefont ";
 @Test void lookup() {assertEquals(List.of(true),i.executeObjects(FONT+"/Demo findfont eq"));}
 @Test void directory() {assertEquals(List.of(true),i.executeObjects(FONT+"pop FontDirectory /Demo known"));}
 @Test void remove() {assertEquals(List.of(false),i.executeObjects(FONT+"pop /Demo undefinefont FontDirectory /Demo known"));}
 @Test void invalid() {assertThrows(IllegalArgumentException.class,()->i.executeObjects("/Demo 1 dict definefont"));}
 @Test void isolation() {i.executeObjects(FONT);assertThrows(IllegalArgumentException.class,()->i.executeObjects("/Demo findfont"));}
}
