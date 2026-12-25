package io.github.carstenartur.postscript.render;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class FontOutlineCacheTest {
    @Test void reuseAndEviction(){
        var metrics=new Java2DFontMetrics();
        var first=metrics.outline("Helvetica","A");
        assertSame(first,metrics.outline("Helvetica","A"));
        assertNotEquals(first,metrics.outline("Helvetica","B"));
        for(int i=0;i<256;i++)metrics.outline("Helvetica","x"+i);
        var again=metrics.outline("Helvetica","A");
        assertEquals(first,again);
        assertNotSame(first,again);
    }
}
