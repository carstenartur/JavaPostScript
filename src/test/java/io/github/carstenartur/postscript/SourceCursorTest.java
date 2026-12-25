package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SourceCursorTest {
 @Test void interleave(){var c=new Lexer.Cursor("read ABC 42",10);assertEquals("read",c.next().text());assertEquals(4,c.position());assertEquals(32,c.readByte());assertEquals(65,c.readByte());assertEquals(66,c.readByte());assertEquals(67,c.readByte());assertEquals("42",c.next().text());assertNull(c.next());assertEquals(-1,c.readByte());}
 @Test void limit(){var c=new Lexer.Cursor("1 2",1);assertEquals("1",c.next().text());assertThrows(IllegalArgumentException.class,c::next);}
 @Test void offsets(){var c=new Lexer.Cursor("% comment\n <41> 2",10);assertEquals(11,c.next().offset());assertEquals(16,c.next().offset());}
 @Test void rawBytes(){var c=new Lexer.Cursor("\u00ff",1);assertEquals(255,c.readByte());assertEquals(-1,c.readByte());}
}
