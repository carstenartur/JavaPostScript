package io.github.carstenartur.postscript;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.zip.DeflaterOutputStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PredictorTest {
    private static byte[] decode(byte[] encoded,String options) throws Exception {
        var compressed=new ByteArrayOutputStream();
        try(var stream=new DeflaterOutputStream(compressed)){stream.write(encoded);}
        var values=new Interpreter(100000).executeStreaming("<"+HexFormat.of().formatHex(compressed.toByteArray())+"> << "+options+" >> /FlateDecode filter 1000 string readstring pop");
        return values.getFirst().toString().getBytes(StandardCharsets.ISO_8859_1);
    }
    @Test void allPngRowFilters() throws Exception {
        // Each row decodes to 10,20,30; the second through fifth rows use Up, Average and Paeth as well.
        byte[] encoded={0,10,20,30,1,10,10,10,2,0,0,0,3,5,5,5,4,0,0,0};
        byte[] expected={10,20,30,10,20,30,10,20,30,10,20,30,10,20,30};
        assertArrayEquals(expected,decode(encoded,"/Predictor 15 /Columns 3"));
    }
    @Test void tiffRgbAndPackedAnd16Bit() throws Exception {
        assertArrayEquals(new byte[]{1,2,3,5,7,9},decode(new byte[]{1,2,3,4,5,6},"/Predictor 2 /Colors 3 /Columns 2"));
        assertArrayEquals(new byte[]{(byte)0x1b},decode(new byte[]{0x15},"/Predictor 2 /BitsPerComponent 2 /Columns 4"));
        assertArrayEquals(new byte[]{0, (byte)255,1,0},decode(new byte[]{0,(byte)255,0,1},"/Predictor 2 /BitsPerComponent 16 /Columns 2"));
    }
    @Test void invalidRowsAndLimits(){
        assertThrows(IllegalArgumentException.class,()->decode(new byte[]{4,1},"/Predictor 15 /Columns 2"));
        assertThrows(IllegalArgumentException.class,()->decode(new byte[]{5,0},"/Predictor 15 /Columns 1"));
        assertThrows(IllegalArgumentException.class,()->decode(new byte[]{0},"/Predictor 2 /Columns 200000"));
    }
}
