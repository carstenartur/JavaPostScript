package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class DictionaryLiteralTest {
 @Test void evaluatedValue() {assertEquals(List.of(3.0),new Interpreter(100).execute("<< /x 1 2 add >> /x get"));}
 @Test void duplicateKey() {assertEquals(List.of(2.0),new Interpreter(100).execute("<< /x 1 /x 2 >> /x get"));}
 @Test void nested() {assertEquals(List.of(4.0),new Interpreter(100).execute("<< /x << /y 4 >> >> /x get /y get"));}
 @Test void oddOperands() {assertThrows(IllegalArgumentException.class,()->new Interpreter(100).executeObjects("<< /x >>"));}
 @Test void missingMark() {assertThrows(IllegalArgumentException.class,()->new Interpreter(100).executeObjects(">>"));}
}
