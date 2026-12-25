package io.github.carstenartur.postscript.eps;

import io.github.carstenartur.postscript.Interpreter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class FileEpsTest {
    @TempDir Path temp;
    private final Interpreter interpreter=new Interpreter(100_000);
    @Test void fileAndByteArrayMatchAcrossLongDataLines() throws Exception {
        String source="%!PS-Adobe-3.0 EPSF-3.0\r\n%%BoundingBox: (atend)\r\n%%EndComments\r\n/row 36000 string def 36000 1 8 [1 0 0 1 0 0] {currentfile row readhexstring pop} image\r\n"+"AB".repeat(36000)+"\r\nshowpage\r\n%%Trailer\r\n%%BoundingBox: 0 0 10 10";
        byte[] bytes=source.getBytes(StandardCharsets.ISO_8859_1);
        Path path=Files.write(temp.resolve("image.eps"),bytes);
        var reader=new EpsReader(interpreter,bytes.length);
        // Independent generous step limit for the image fixture.
        var imageInterpreter=new Interpreter(300_000);
        var file=reader.readStreaming(path);var buffer=reader.readStreaming(bytes);
        assertEquals(buffer.viewport(),file.viewport());
        assertEquals(buffer.interpret(imageInterpreter),file.interpret(imageInterpreter));
        assertThrows(IllegalArgumentException.class,()->new EpsReader(interpreter,bytes.length-1).readStreaming(path));
    }
    @Test void inputSizeRecheckedOnSecondPass() throws Exception {
        String source="%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: 0 0 1 1\nshowpage";
        Path path=Files.writeString(temp.resolve("changed.eps"),source);
        var file=new EpsReader(interpreter,source.length()).readStreaming(path);
        Files.writeString(path,source+"\n% more");
        assertThrows(IllegalArgumentException.class,()->file.interpret(interpreter));
    }
}
