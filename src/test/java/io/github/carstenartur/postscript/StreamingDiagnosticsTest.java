package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class StreamingDiagnosticsTest {
 @Test void nested(){var e=assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeStreaming("/f {true 1 add} bind def f"));assertTrue(e.getMessage().contains("operator add"));assertTrue(e.getMessage().contains("operator f"));assertTrue(e.getMessage().contains("source offset"));}
 @Test void compiledUnchanged(){var e=assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeObjects("true 1 add"));assertEquals("typecheck",e.getMessage());}
}
