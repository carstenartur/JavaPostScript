package io.github.carstenartur.postscript;

import java.util.HexFormat;
import java.util.List;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DispatchRegressionTest {
    private final Interpreter vm=new Interpreter(100000);
    @Test void binaryFontInputLeavesFollowingToken(){
        byte[] bytes=HexFormat.of().parseHex("d9d66f632a4812fbae89f8a58f6531e5c87ba80e5ac7f297101b41ac04d77f83c3f9765d1fd90889308603303f98000e9cbcd198912be9");
        var ps="currentfile eexec "+new String(bytes,StandardCharsets.ISO_8859_1)+"\nx";
        assertEquals(List.of(42d),vm.executeStreaming(ps));
        assertEquals(List.of(42d),vm.executeStreaming("currentfile eexec  \r\n"+HexFormat.of().formatHex(bytes)+"\nx"));
        assertThrows(IllegalArgumentException.class,()->vm.executeStreaming("currentfile eexec d9d6x"));
    }
    @Test void radixTokens(){
        String ps="2#1111 16#fF 36#Z (8#10 rest) cvi (2#11) cvr (16#ff rest) token pop exch pop";
        var expected=List.of(15d,255d,35d,8d,3d,255d);
        assertEquals(expected,vm.execute(ps));
        assertEquals(expected,vm.executeStreaming(ps));
        for(String text:List.of("2#","2#2","-16#FF","1#0","37#0","16#fg","12x"))
            assertThrows(IllegalArgumentException.class,()->vm.execute("("+text+") cvi"));
        assertEquals(List.of(7d),vm.execute("/2#2 7 def 2#2"));
    }
    @Test void globalProcedureLifetime(){
        assertEquals(List.of(true,true,17d),vm.executeObjects("save true setglobal {{17} (a)} false setglobal exch restore dup gcheck exch exec gcheck exch exec"));
        assertEquals(List.of(9d),vm.execute("true setglobal /p {1} def false setglobal save /p load 0 9 put restore p"));
        assertThrows(IllegalArgumentException.class,()->vm.execute("true setglobal {1} false setglobal 0 2 array put"));
    }
    @Test void uncoloredPatternComponentsAndInk(){
        String ps="/p << /PatternType 1 /PaintType 2 /TilingType 1 /BBox [0 0 4 4] /XStep 4 /YStep 4 "+
                "/PaintProc {pop 0 0 2 4 rectfill} >> matrix makepattern def [/Pattern /DeviceCMYK] setcolorspace "+
                "true setoverprint .3 .2 .1 .4 p setcolor ";
        assertEquals(List.of(.3,.2,.1,.4),vm.execute(ps+"currentcolor pop"));
        var ink=vm.render(ps+"0 0 8 8 rectfill").drawings().getFirst().ink();
        assertTrue(ink.overprint());
        assertEquals(.3,ink.cyan());
        assertEquals(.4,ink.black());
    }
    @Test void sixteenBitSamples(){
        var rgb=vm.render("2 1 16 [2 0 0 -1 0 1] <0000ffff> <5555aaaa> <ffff0000> true 3 colorimage").drawings().getFirst().raster();
        assertEquals(85,rgb.sample(0,0,1));
        assertEquals(170,rgb.sample(1,0,1));
        assertEquals(255,rgb.sample(1,0,0));
        assertThrows(IllegalArgumentException.class,()->vm.render("2 1 16 [2 0 0 -1 0 1] <001122> image"));
        var managed=new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,
                (c,m,y,k)->new GraphicsModel.Color(c*255,0,0));
        var result=managed.render("1 1 16 [1 0 0 -1 0 1] <0080000000000000> false 4 colorimage").drawings().getFirst().raster();
        assertEquals(127,result.sample(0,0,0));
    }
}
