package io.github.carstenartur.postscript;
import io.github.carstenartur.document.font.VariationStore;

import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VariationAdvanceTest {
    // One region and two rows. Explicit map reverses row order and repeats the last entry.
    private static byte[] metrics(){
        return HexFormat.of().parseHex(("00010000 00000014 00000036 00000000 00000000 "+
                "0001 0000000c 0001 00000016 0001 0001 0000 4000 4000 "+
                "0002 0001 0001 0000 ff38 012c 0000 0002 0100").replace(" ",""));
    }
    @Test void remapSignedAdvances(){
        var variation=new VariationStore(metrics(),new double[]{.5},true);
        assertEquals(150,variation.delta(0));
        assertEquals(-100,variation.delta(1));
        assertEquals(-100,variation.delta(10));
    }
    @Test void truncatedTable(){
        byte[] raw=metrics();
        for(int n=0;n<raw.length;n++){
            byte[] sample=java.util.Arrays.copyOf(raw,n);
            assertThrows(IllegalArgumentException.class,()->new VariationStore(sample,new double[]{1},true).delta(0));
        }
    }
}
