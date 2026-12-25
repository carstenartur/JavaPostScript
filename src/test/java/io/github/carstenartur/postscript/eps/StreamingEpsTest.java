package io.github.carstenartur.postscript.eps;
import io.github.carstenartur.postscript.Interpreter;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class StreamingEpsTest {
 @Test void rawInput(){
    var interpreter=new Interpreter(1000);
    var reader=new EpsReader(interpreter,1000);
    var bytes=("%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: 0 0 100 100\n%%EndComments\n"
      +"currentfile read A pop 0 moveto 80 80 lineto stroke\n").getBytes(StandardCharsets.ISO_8859_1);
    var document=reader.readStreaming(bytes);
    assertEquals(1,document.interpret(interpreter).drawings().size());
    assertThrows(IllegalArgumentException.class,()->reader.read(bytes).interpret(interpreter));
 }
}
