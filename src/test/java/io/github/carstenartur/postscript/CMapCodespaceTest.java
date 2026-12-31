package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CMapCodespaceTest {
    private static CMapIndex.Range box(int length,long first,long last){
        return new CMapIndex.Range(length,first,last,-1,0,false);
    }

    @Test void perByteBoundsAndPartialMatches(){
        var index=new CMapIndex(List.of(box(1,32,126),box(2,0x8140,0x824f),
                box(3,0x815122,0x815127)),List.of(),()->{});
        assertFalse(index.covers(2,0x8140,0x824f,()->{}));
        assertTrue(index.covers(2,0x8240,0x824f,()->{}));
        assertEquals(1,index.decode("\377AB",0,()->{}).end());
        assertEquals(2,index.decode("\201ZA",0,()->{}).end());
        assertEquals(3,index.decode("\201QZA",0,()->{}).end());
        assertEquals(2,index.decode("\201Q",0,()->{}).end());
        assertThrows(IllegalArgumentException.class,()->index.decode("\201ZA",0,()->{},false));
    }

    @Test void noExpansionOfFourByteRanges(){
        var index=new CMapIndex(List.of(box(4,0x00000040L,0xffffff4fL)),
                List.of(new CMapIndex.Range(4,0xffffff41L,0xffffff41L,13,0,false)),()->{});
        assertEquals(13,index.decode("\377\377\377A",0,()->{}).cid());
        assertFalse(index.covers(4,0x70,0x7f,()->{}));
        assertThrows(IllegalArgumentException.class,()->
                new CMapIndex(List.of(box(2,0x8180,0x8240)),List.of(),()->{}));
    }
}
