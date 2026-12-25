package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class PatternDefinitionTest {
 private final Interpreter i=new Interpreter(1000);
 private static final String PATTERN="<< /PatternType 1 /PaintType 1 /TilingType 1 /BBox [0 0 10 10] /XStep 10 /YStep 10 /PaintProc {pop} >> ";
 @Test void create() {assertEquals(List.of(1.0),i.execute(PATTERN+"matrix makepattern /PatternType get"));}
 @Test void transform() {assertEquals(List.of(4.0),i.execute("4 5 translate "+PATTERN+"matrix makepattern /PatternMatrix get 4 get"));}
 @Test void readonly() {assertEquals(List.of(false),i.executeObjects(PATTERN+"matrix makepattern wcheck"));}
 @Test void invalid() {assertThrows(IllegalArgumentException.class,()->i.executeObjects(PATTERN.replace("/XStep 10","/XStep 0")+"matrix makepattern"));}
}
