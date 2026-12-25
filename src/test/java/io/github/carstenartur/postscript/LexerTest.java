package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class LexerTest {
 @Test void adjacentTokens() {
   var t=Lexer.scan("/x{1 2 add}def",20);
   assertEquals(7,t.size());
   assertEquals(Lexer.Kind.LITERAL_NAME,t.getFirst().kind());
 }
 @Test void strings() { assertEquals("a(b)%c\n",Lexer.scan("(a(b)%c\\n)",10).getFirst().text()); }
 @Test void comments() { assertEquals(2,Lexer.scan("1% hi\r2",10).size()); }
 @Test void octal() { assertEquals("A",Lexer.scan("(\\101)",10).getFirst().text()); }
 @Test void invalidString() { assertThrows(IllegalArgumentException.class,()->Lexer.scan("(abc",10)); }
 @Test void limits() { assertThrows(IllegalArgumentException.class,()->Lexer.scan("1 2",1)); }
}
