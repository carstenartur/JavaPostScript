package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StreamWindowTest {
    @Test void lookaheadAndRawBytesSurviveWindowBoundaries() {
        String name="x".repeat(9000);
        String input=" ".repeat(8191)+"/"+name+"\r\n\u00ff\0 42";
        for(int chunk:new int[]{1,17,8192}){
            var stream=new ByteArrayInputStream(input.getBytes(StandardCharsets.ISO_8859_1)){
                @Override public int read(byte[] b,int off,int len){
                    return super.read(b,off,Math.min(chunk,len));
                }
            };
            var cursor=Lexer.Cursor.fromStream(stream,2,input.length());
            assertEquals(new Lexer.Token(Lexer.Kind.LITERAL_NAME,name,8191),cursor.next());
            cursor.consumeTokenSeparator();
            assertEquals(255,cursor.peekByte());
            assertEquals(255,cursor.readByte());
            assertEquals(0,cursor.readByte());
            assertEquals(new Lexer.Token(Lexer.Kind.NUMBER,"42",input.length()-2),cursor.next());
            assertNull(cursor.next());
            assertEquals(-1,cursor.readByte());
        }
    }

    @Test void probeOnlyWhenTheNextByteIsRequested() {
        var cursor=Lexer.Cursor.fromStream(new ByteArrayInputStream(new byte[8193]),1,8192);
        for(int n=0;n<8192;n++)assertEquals(0,cursor.readByte());
        assertThrows(IllegalArgumentException.class,cursor::peekByte);
    }

    @Test void reportReadFailureInsteadOfEndOfFile() {
        var cursor=Lexer.Cursor.fromStream(new InputStream(){
            @Override public int read() throws IOException {throw new IOException("read failed");}
        },1,1);
        assertThrows(UncheckedIOException.class,cursor::next);
    }

    @Test void rawReadsKeepOffsetsAndHonorLimitBeforeResumingTokens() {
        byte[] input=("a".repeat(16385)+" 123 ").getBytes(StandardCharsets.US_ASCII);
        var cursor=Lexer.Cursor.fromStream(new ByteArrayInputStream(input),2,input.length);
        for(int i=0;i<16385;i++)assertEquals('a',cursor.readByte());
        assertEquals(new Lexer.Token(Lexer.Kind.NUMBER,"123",16386),cursor.next());
        assertNull(cursor.next());
        var limited=Lexer.Cursor.fromStream(new ByteArrayInputStream(input),2,8192);
        for(int i=0;i<8192;i++)assertEquals('a',limited.readByte());
        assertThrows(IllegalArgumentException.class,limited::readByte);
    }

    @Test void onlyAsciiHexDigitsAreAccepted() {
        for(int i=0;i<256;i++)assertEquals(Character.digit(i,16),Lexer.hexDigit(i));
        assertEquals(-1,Lexer.hexDigit(-1));
        assertEquals(-1,Lexer.hexDigit(0x141));
    }
}
