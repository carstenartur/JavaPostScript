package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class FilteredCursorTest {
 @Test void lazy(){String s="12 /a (x)";int[] p={0};var c=new Lexer.Cursor(()->p[0]<s.length()?s.charAt(p[0]++):-1,10);assertEquals(0,p[0]);assertEquals("12",c.next().text());assertEquals(3,p[0]);assertEquals(32,c.readByte());assertEquals("a",c.next().text());assertEquals("x",c.next().text());assertNull(c.next());}
 @Test void limit(){var c=new Lexer.Cursor(()->65,1);assertThrows(IllegalArgumentException.class,c::next);}
}
