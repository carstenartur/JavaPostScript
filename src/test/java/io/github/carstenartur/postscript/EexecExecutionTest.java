package io.github.carstenartur.postscript;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class EexecExecutionTest {
 @Test void encryptedDefinition(){var i=new Interpreter(1000);assertEquals(List.of(42.0),i.executeStreaming("currentfile eexec d9d66f632a4812fbae89f8a58f6531e5c87ba80e5ac7f297101b41ac04d77f83c3f9765d1fd90889308603303f98000e9cbcd198912be9\n x"));}
 @Test void readOnlySystemScope(){
     var error=assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeStreaming("currentfile eexec d9d66f6370d542d7d77710141aad74075a65e2f8f97e740d3d060fb7d056da29b1c3c198"));
     assertTrue(error.getMessage().contains("invalidaccess"));
 }
 @Test void invalidInput(){assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeStreaming("currentfile eexec zz"));}
 @Test void compiledRejected(){assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeObjects("currentfile eexec"));}
}
