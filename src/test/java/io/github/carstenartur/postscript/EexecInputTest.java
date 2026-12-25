package io.github.carstenartur.postscript;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class EexecInputTest {
 @Test void decode(){
    var cursor=new Lexer.Cursor("d9d66f63\n1ecce8",100);
    var input=new EexecInput(cursor,()->{});
    assertEquals(65,input.read());assertEquals(66,input.read());assertEquals(67,input.read());assertEquals(-1,input.read());
 }
 @Test void truncatedPrefix(){assertThrows(IllegalArgumentException.class,()->new EexecInput(new Lexer.Cursor("00",100),()->{}));}
 @Test void invalidHex(){assertThrows(IllegalArgumentException.class,()->new EexecInput(new Lexer.Cursor("zz",100),()->{}));}
 @Test void budget(){int[] remaining={8};var input=new EexecInput(new Lexer.Cursor("d9d66f631ecce8",100),()->{if(remaining[0]--<=0)throw new IllegalArgumentException("limitcheck");});assertThrows(IllegalArgumentException.class,input::read);}
}
