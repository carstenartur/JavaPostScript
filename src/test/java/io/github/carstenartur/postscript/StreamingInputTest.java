package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StreamingInputTest {
    private static ByteArrayInputStream stream(String s){return new ByteArrayInputStream(s.getBytes(StandardCharsets.ISO_8859_1));}
    private static Interpreter interpreter(int bytes){return new Interpreter(100_000,(name,text)->{throw new UnsupportedOperationException();},bytes,100_000,100_000);}
    @Test void cursorOffsetsAndLookaheadAcrossWindows(){
        String s=" ".repeat(8190)+"99 /name (a\\n(b)) <123>";
        var cursor=Lexer.Cursor.fromStream(stream(s),100,100_000);
        assertEquals(new Lexer.Token(Lexer.Kind.NUMBER,"99",8190),cursor.next());
        assertEquals(32,cursor.readByte());
        assertEquals("name",cursor.next().text());
        assertEquals("a\n(b)",cursor.next().text());
        assertEquals("\u00120",cursor.next().text());
        assertNull(cursor.next());
    }
    @Test void inputLimitCountsDiscardedBytes(){
        String input="%"+"a".repeat(30_000)+"\n42";
        assertEquals(List.of(42.0),interpreter(input.length()).executeStreaming(stream(input)));
        assertThrows(IllegalArgumentException.class,()->interpreter(input.length()-1).executeStreaming(stream(input)));
    }
    @Test void compileUsesTheConfiguredSourceLimit(){
        assertThrows(IllegalArgumentException.class,()->interpreter(2).compile("1 2"));
        String input="%"+"a".repeat(1_000_000)+"\n42";
        assertEquals(List.of(42.0),interpreter(input.length()).execute(input));
    }
    @Test void rawImageDataAndPostImageTokens(){
        String hex="AB".repeat(9000);
        String ps="/row 9000 string def 9000 1 8 [1 0 0 1 0 0] {currentfile row readhexstring pop} image\n"+hex+"\nshowpage";
        var interpreter=interpreter(ps.length());
        assertEquals(interpreter.renderStreaming(ps),interpreter.renderStreaming(stream(ps)));
    }
    @Test void pagesFromStream(){assertEquals(2,interpreter(1000).renderPagesStreaming(stream("showpage showpage")).size());}
}
