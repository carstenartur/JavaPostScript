package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class EexecExecutionTest {
 @Test void encryptedDefinition(){var i=new Interpreter(1000);assertEquals(List.of(42.0),i.executeStreaming("currentfile eexec d9d66f6370d542d7d77710141aad74075a65e2f8f97e740d3d060fb7d056da29b1c3c198\n x"));}
 @Test void invalidInput(){assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeStreaming("currentfile eexec zz"));}
 @Test void compiledRejected(){assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeObjects("currentfile eexec"));}
}
