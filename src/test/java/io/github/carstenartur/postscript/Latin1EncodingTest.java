package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class Latin1EncodingTest {
 private final Interpreter i=new Interpreter(1000);
 @Test void length(){assertEquals(List.of(256.0),i.execute("ISOLatin1Encoding length"));}
 @Test void glyphs(){assertEquals(List.of(new Interpreter.Name("A"),new Interpreter.Name("adieresis")),i.executeObjects("ISOLatin1Encoding 65 get ISOLatin1Encoding 228 get"));}
 @Test void lookup(){assertEquals(List.of(256.0),i.execute("systemdict /ISOLatin1Encoding get length"));}
 @Test void readonly(){assertThrows(IllegalArgumentException.class,()->i.executeObjects("ISOLatin1Encoding 65 /B put"));}
}
