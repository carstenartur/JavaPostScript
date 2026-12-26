package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StreamBoundaryTest {
    private final Interpreter vm=new Interpreter(100000);
    @Test void eexecSources(){
        // userdict begin /x 42 def end currentfile closefile
        String stream="<d9d66f632a4812fbae89f8a58f6531e5c87ba80e5ac7f297101b41ac04d77f83c3f9765d1fd90889308603303f98000e9cbcd198912be9>";
        for(String filter:List.of("", " /ReusableStreamDecode filter")){
            assertEquals(List.of(42d,3d),vm.execute(stream+filter+" eexec x countdictstack"));
        }
        assertThrows(IllegalArgumentException.class,()->vm.execute(stream+" noaccess eexec"));
        assertEquals(List.of(3d,7d),vm.execute("{<d9d66f6370d542d7d77710141aad74075a65e2f8f97e740d3d060fb7d056da29b1c3c1b2> eexec} stopped {clear} if countdictstack /x 7 def x"));
    }
    @Test void aliasesPreserveExecutableAttribute(){
        assertEquals(List.of(true,true,true),vm.executeObjects("(abc) cvx (b) search pop xcheck exch xcheck 3 -1 roll xcheck"));
        assertEquals(List.of(9d),vm.execute("4 5 (aadd) cvx 1 3 getinterval cvn exec"));
        assertEquals(List.of(true,true),vm.executeObjects("42 9 string cvx cvs xcheck 42 16 9 string cvx cvrs xcheck"));
        assertThrows(IllegalArgumentException.class,()->vm.executeObjects("(private) noaccess cvn"));
    }
    @Test void survivingStringAndLocalArray(){
        assertEquals(List.of("a42d",0d),vm.executeObjects("/s (abcd) def /a [0] def save s 1 (42) putinterval a 0 3 put restore s a 0 get"));
        assertThrows(IllegalArgumentException.class,()->vm.executeObjects("save 3 string exch restore"));
    }
    @Test void longTokenAndRawLookahead(){
        String name="z".repeat(70000);
        var bytes=("/"+name+" "+(char)255+" 42").getBytes(StandardCharsets.ISO_8859_1);
        var cursor=Lexer.Cursor.fromStream(new ByteArrayInputStream(bytes),10,bytes.length);
        assertEquals(name,cursor.next().text());
        assertEquals(32,cursor.readByte());
        assertEquals(255,cursor.readByte());
        assertEquals("42",cursor.next().text());
        assertNull(cursor.next());
    }
    @Test void packedRowsAndColorPrecision(){
        var gray=vm.render("1 2 12 [1 0 0 -2 0 2] <555faaa0> image").drawings().getFirst().raster();
        assertEquals(85,gray.sample(0,0,0));
        assertEquals(170,gray.sample(0,1,0));
        var host=new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,
                (c,m,y,k)->new GraphicsModel.Color(c*255,0,0));
        for(String source:List.of("<008000000000> false","<0080> <0000> <0000> <0000> true")){
            var raster=host.render("1 1 12 [1 0 0 -1 0 1] "+source+" 4 colorimage").drawings().getFirst().raster();
            assertEquals(127,raster.sample(0,0,0));
        }
    }
}
