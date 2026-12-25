package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class NativeFontShowTest {
 @Test void width(){var i=new Interpreter(10000);assertEquals(List.of(500.0,0.0),i.execute("/F << /FontType 1 /FontName /F /FontMatrix [1 0 0 1 0 0] /Encoding 256 array /Private << /lenIV -1 >> /CharStrings << /A <8bf8880d0e> >> >> dup /Encoding get 65 /A put definefont setfont (A) stringwidth"));}
}
