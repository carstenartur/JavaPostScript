package io.github.carstenartur.postscript;
import io.github.carstenartur.document.font.UnicodeCmap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HostFontMapTest {
    @Test void suppliedFontIsIsolated() throws Exception {
        var fixture=Files.readString(Path.of("browser/triangle-fixture.ps"));
        int start=fixture.indexOf("/sfnts [<")+9;
        var data=HexFormat.of().parseHex(fixture.substring(start,fixture.indexOf('>',start)));
        var provider=new HostFontMap(Map.of("Helvetica",data));
        java.util.Arrays.fill(data,(byte)0);
        assertEquals(1200,provider.advance("Helvetica","AA").x(),1e-8);
        assertFalse(provider.outline("Helvetica","A").isEmpty());
        assertThrows(IllegalArgumentException.class,()->provider.advance("Times-Roman","A"));
    }

    @Test void cmap12AndTruncatedGroups(){
        var data=HexFormat.of().parseHex("000000010003000a0000000c000c00000000001c0000000000000001000000410000004200000003");
        int[] mapping=new int[256];
        UnicodeCmap.decodeBytes(data,mapping);
        assertEquals(3,mapping[65]);
        assertEquals(4,mapping[66]);
        for(int i=0;i<data.length;i++){
            byte[] truncated=java.util.Arrays.copyOf(data,i);
            assertThrows(IllegalArgumentException.class,()->UnicodeCmap.decodeBytes(truncated,mapping));
        }
    }
}
