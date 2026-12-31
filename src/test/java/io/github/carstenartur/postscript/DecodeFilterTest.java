package io.github.carstenartur.postscript;

import java.io.ByteArrayOutputStream;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.DeflaterOutputStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DecodeFilterTest {
    private final Interpreter interpreter=new Interpreter(100_000);
    private String decode(String literal,String filter){
        var values=interpreter.executeStreaming(literal+" /"+filter+" filter 100 string readstring pop");
        return values.getFirst().toString();
    }
    @Test void hexAndAscii85(){
        assertEquals("ABC@",decode("(41 42 43 4>)","ASCIIHexDecode"));
        assertEquals("Hello, world!",decode("(87cURD_*#TDfTZ\\)+T~>)","ASCII85Decode"));
        assertEquals("\0\0\0\0",decode("(z~>)","ASCII85Decode"));
        assertEquals("Hello",interpreter.executeStreaming("<~87cURDZ~>").getFirst().toString());
    }
    @Test void runLength(){assertEquals("ABCZZZZ",decode("<02414243FD5A80>","RunLengthDecode"));}
    @Test void flateAndChainedFilters() throws Exception {
        var bytes=new ByteArrayOutputStream();
        try(var out=new DeflaterOutputStream(bytes)){out.write("Hello world".getBytes(java.nio.charset.StandardCharsets.US_ASCII));}
        String hex=HexFormat.of().formatHex(bytes.toByteArray());
        assertEquals("Hello world",decode("<"+hex+">","FlateDecode"));
        assertEquals("Hello world",decode("("+hex+">) /ASCIIHexDecode filter","FlateDecode"));
    }
    private static String pack(int... codes){
        int bits=0,buffer=0;var out=new ByteArrayOutputStream();
        for(int code:codes){buffer=(buffer<<9)|code;bits+=9;while(bits>=8){bits-=8;out.write(buffer>>>bits);}}
        if(bits>0)out.write(buffer<<(8-bits));
        return HexFormat.of().formatHex(out.toByteArray());
    }
    @Test void lzwSpecialCodeAndClear(){
        assertEquals("ABABCCC",decode("<"+pack(256,65,66,258,256,67,258,257)+">","LZWDecode"));
    }
    @Test void lzwUnitLengthsBitOrdersAndTableReset(){
        // CLEAR, 1, 2, first dictionary code (1 2), CLEAR, max, next code (max max), EOD.
        var high=List.of("812a87a9","8045283e51","8010a281f8a1","800414280fe141","80010282807f8281","800040502803fe0501");
        var low=List.of("18a2789a","3008099f8c","602088e02786","c0804008fc0983","80010282807f8281","0003081008f09fc080");
        for(int size=3;size<=8;size++){
            int max=(1<<size)-1;
            var expected=new String(new int[]{1,2,1,2,max,max,max},0,7);
            for(boolean little:List.of(false,true)){
                var bits=(little?low:high).get(size-3);
                assertEquals(expected,decode("<"+bits+"> << /UnitLength "+size+" /LowBitFirst "+little+" >>","LZWDecode"));
            }
        }
        for(var invalid:List.of("/UnitLength 2","/UnitLength 9","/UnitLength 4 /Predictor 2","/LowBitFirst 0"))
            assertThrows(IllegalArgumentException.class,()->decode("<812a87a9> << "+invalid+" >>","LZWDecode"));
    }
    @Test void invalidData(){
        assertThrows(IllegalArgumentException.class,()->decode("(G>)","ASCIIHexDecode"));
        assertThrows(IllegalArgumentException.class,()->decode("(!~>)","ASCII85Decode"));
        assertThrows(IllegalArgumentException.class,()->decode("<02AA>","RunLengthDecode"));
        assertThrows(IllegalArgumentException.class,()->decode("<0001>","FlateDecode"));
        assertThrows(IllegalArgumentException.class,()->decode("<"+pack(256,300,257)+">","LZWDecode"));
    }
    @Test void filterFileImageAndRemainingProgram(){
        var page=interpreter.renderStreaming("2 1 8 [1 0 0 1 0 0] currentfile /ASCIIHexDecode filter image\n00ff>\nshowpage");
        assertArrayEquals(new byte[]{0,(byte)255},page.drawings().getFirst().raster().samples());
        assertEquals(List.of(42.0),interpreter.executeStreaming("/f currentfile /ASCIIHexDecode filter def f 2 string readstring\n00ff>\npop pop 42"));
    }
    @Test void closedFileAndBudget(){
        assertEquals(List.of(false),interpreter.executeStreaming("(41>) /ASCIIHexDecode filter dup closefile read"));
        assertThrows(IllegalArgumentException.class,()->new Interpreter(100).executeStreaming("("+"41".repeat(100)+">) /ASCIIHexDecode filter 100 string readstring"));
    }
}
