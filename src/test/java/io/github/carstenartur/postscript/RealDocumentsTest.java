package io.github.carstenartur.postscript;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RealDocumentsTest {
    private final Interpreter ps=new Interpreter(100000);
    @Test void onlyLiveFiltersConsumeOpenSlots(){
        assertEquals(1d,ps.execute("400 { (41>) /ASCIIHexDecode filter read pop pop } repeat 1").getFirst());
        assertThrows(IllegalArgumentException.class,()->ps.execute("129 { (41>) /ASCIIHexDecode filter } repeat"));
    }
    @Test void stringKeysFollowNameBindings(){
        assertEquals(17d,ps.execute("(a) 10 def (a) 13 store (a) load << (b) 4 >> /b get add").getFirst());
        assertEquals(1d,ps.execute("(add) where { pop 1 } { 0 } ifelse").getFirst());
    }
    @Test void systemValuesAndLiteralArrays(){
        assertEquals(3d,ps.execute("systemdict /languagelevel get 0 add").getFirst());
        assertEquals(2d,ps.execute("[1 2] bind length").getFirst());
    }
    @Test void defaultAndAnonymousFonts(){
        assertEquals(true,ps.executeObjects("currentfont rootfont eq").getFirst());
        assertEquals(false,ps.executeObjects("currentfont /FontMatrix get wcheck").getFirst());
        String anonymous="/F << /FontType 3 /FontMatrix [1 0 0 1 0 0] /BuildChar {pop pop 3 0 setcharwidth} >> def F dup definefont ";
        assertEquals(true,ps.executeObjects(anonymous+"F findfont eq").getFirst());
        assertEquals(3d,ps.execute(anonymous+"setfont (a) stringwidth pop").getFirst());
    }
    @Test void colorantStrings(){
        assertEquals(.25,ps.execute("[/Separation (schwarz) /DeviceGray {1 exch sub}] setcolorspace .25 setcolor currentcolor").getFirst());
        assertThrows(IllegalArgumentException.class,()->ps.execute("[/DeviceN [(A) /A] /DeviceGray {pop}] setcolorspace"));
    }
    @Test void intervalsShareBytesAndCheckBounds(){
        assertEquals(255d,ps.execute("/s 8192 string def s 8190 2 getinterval 1 255 put s 8191 get").getFirst());
        assertThrows(IllegalArgumentException.class,()->ps.execute("20 string 19 2 getinterval"));
    }
}
