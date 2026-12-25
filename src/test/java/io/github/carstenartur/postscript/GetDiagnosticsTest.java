package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GetDiagnosticsTest {
 @Test void streaming(){var e=assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeStreaming("1 /x get"));assertTrue(e.getMessage().contains("get target=Double, key=Name"));}
 @Test void compiled(){var e=assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeObjects("1 /x get"));assertEquals("typecheck",e.getMessage());}
}
