package io.github.carstenartur.postscript;

import java.util.HexFormat;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GlyphVariationsTest {
    private static byte[] data(String text){return HexFormat.of().parseHex(text.replace(" ",""));}
    // One wght axis in [100,900] with default 400.
    private static final byte[] AXES=data("00010000 0010 0002 0001 0014 0000 0008 77676874 00640000 01900000 03840000 0000 0100");
    // Embedded peak, sparse private points 0 and 2, X deltas 0 and 100. All Y deltas zero.
    private static final byte[] DELTAS=data("00010000 0001 0000 00000000 0001 0000 00000018 0000 0009 "+
        "0001 000a 0008 a000 4000 02010002 010064 81");
    private static GlyphVariations.Shift evaluate(byte[] avar,byte[] program,double weight,int budget){
        var variation=new GlyphVariations(AXES,avar,program,1,Map.of("wght",weight));
        return variation.shift(0,new int[]{0,25,100},new int[]{0,0,0},new int[]{2},new int[]{budget});
    }
    @Test void sparseInterpolation(){
        var shift=evaluate(null,DELTAS,650,100);
        assertArrayEquals(new double[]{0,12.5,50,0,0,0,0},shift.x());
        assertEquals(0,shift.width());assertEquals(0,shift.height());
        assertEquals(0,evaluate(null,DELTAS,100,100).x()[1]);
        var mapping=data("00010000 0000 0001 0004 c000c000 00000000 20001000 40004000");
        assertEquals(6.25,evaluate(mapping,DELTAS,650,100).x()[1]);
    }
    @Test void malformedDataAndBudget(){
        assertThrows(IllegalArgumentException.class,()->evaluate(null,DELTAS,901,100));
        assertThrows(IllegalArgumentException.class,()->evaluate(null,DELTAS,650,1));
        assertThrows(IllegalArgumentException.class,()->evaluate(new byte[8],DELTAS,650,100));
        for(int i=0;i<DELTAS.length;i++){
            byte[] truncated=java.util.Arrays.copyOf(DELTAS,i);
            assertThrows(IllegalArgumentException.class,()->evaluate(null,truncated,650,100));
        }
        byte[] bad=DELTAS.clone();bad[37]=10;
        assertThrows(IllegalArgumentException.class,()->evaluate(null,bad,650,100));
    }
}
