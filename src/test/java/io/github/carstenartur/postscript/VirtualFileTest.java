package io.github.carstenartur.postscript;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VirtualFileTest {
    private static byte[] bytes(String s){return s.getBytes(StandardCharsets.ISO_8859_1);}
    private final VirtualFileSystem files=new VirtualFileSystem(Map.of("lines",bytes("abc\r\ndef\nxyz"),"code",bytes("2 3 add"),"tokens",bytes("12 /abc {3 4 add}")),Set.of("output","%stdout"),1000);
    private final Interpreter i=new Interpreter(10000,(name,text)->new GraphicsModel.Point(0,0),10000,1000,1000,null,null,files);
    @Test void readAndRun(){
        var values=i.executeObjects("/f (lines) (r) file def f bytesavailable f 4 string readline f 4 string readline f 4 string readline f status f resetfile f read f closefile f status (code) run");
        assertEquals(List.of(12.0,"abc",true,"def",true,"xyz",false,true,97.0,true,false,5.0),values.stream().map(v->v instanceof PsString?v.toString():v).toList());
    }
    @Test void seekAndPosition(){
        assertEquals(List.of(0.0,97.0,true,1.0,102.0,true,8.0),i.executeObjects("/f (lines) (r) file def f fileposition f read f fileposition f 7 setfileposition f read f fileposition"));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects("(lines) (r) file 99 setfileposition"));
    }
    @Test void outputSeek(){
        assertEquals(List.of(3.0,2.0),i.executeObjects("/f (output) (w) file def f (abc) writestring f fileposition f 1 setfileposition f 88 write f fileposition f closefile"));
        assertArrayEquals(bytes("aXc"),files.output("output"));
        i.executeObjects("/f (output) (a) file def f 0 setfileposition f 90 write f closefile");
        assertArrayEquals(bytes("aXcZ"),files.output("output"));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects("(output) (w) file 99 setfileposition"));
    }
    @Test void writesAreAuthorizedAndBounded(){
        i.executeObjects("/f (output) (w) file def f (abc) writestring f 10 write f closefile (hello) print flush");
        assertArrayEquals(bytes("abc\n"),files.output("output"));
        assertArrayEquals(bytes("hello"),files.output("%stdout"));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects("(/etc/passwd) (r) file"));
        assertThrows(IllegalArgumentException.class,()->new Interpreter(1000).executeObjects("(output) (w) file"));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects("(forbidden) (w) file"));
    }
    @Test void decodedTokensShareRawPosition(){
        assertEquals(List.of(12.0,65.0,true),i.executeObjects("/f (31322041>) /ASCIIHexDecode filter def f token pop f read"));
    }
    @Test void tokens(){
        var result=i.executeObjects("(12 /abc) token pop exch token pop exch pop /f (tokens) (r) file def f token pop f token pop f token pop exec f token");
        assertEquals(List.of(12.0,new Interpreter.Name("abc"),12.0,new Interpreter.Name("abc"),7.0,false),result);
    }
}
