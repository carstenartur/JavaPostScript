package io.github.carstenartur.postscript;
import io.github.carstenartur.document.font.UnicodeCmap;

import io.github.carstenartur.postscript.render.InkPlateRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.ByteBuffer;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DistributionCoverageTest {
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType());

    @Test void copiesAndRestore(){
        String page=" 0 0 4 4 rectfill showpage ";
        assertEquals(3,vm.renderPages("/#copies 3 def"+page).size());
        assertEquals(5,vm.renderPages("/#copies 3 def << /NumCopies 2 >> setpagedevice"+page+
                "<< /NumCopies null >> setpagedevice"+page).size());
        assertEquals(4,vm.renderPages("/#copies 3 def save /#copies 1 def"+page+"restore"+page).size());
        assertThrows(IllegalArgumentException.class,()->vm.renderPages("/#copies 101 def"+page));
    }
    @Test void byteIterationReadsLiveViews(){
        assertEquals(List.of(1d,255d),vm.execute("/s <000102> def s 1 2 getinterval {s 2 255 put} forall"));
        assertThrows(IllegalArgumentException.class,()->vm.execute("2 string noaccess {} forall"));
    }
    @Test void cmykImageAndPaintedMask(){
        var view=new Viewport(0,0,2,1);
        var plate=new InkPlateRenderer("Cyan",1,100);
        var image=vm.render("2 1 scale 2 1 8 [2 0 0 -1 0 1] <ff000000000000ff> false 4 colorimage");
        assertEquals(0,plate.render(image,view).getRGB(0,0)&255);
        assertEquals(255,plate.render(image,view).getRGB(1,0)&255);
        assertEquals(0,new InkPlateRenderer("Black",1,100).render(image,view).getRGB(1,0)&255);
        var mask=vm.render("1 0 0 0 setcmykcolor 2 1 scale 2 1 true [2 0 0 -1 0 1] <80> imagemask");
        assertEquals(0,plate.render(mask,view).getRGB(0,0)&255);
        assertEquals(255,plate.render(mask,view).getRGB(1,0)&255);
    }
    @Test void maskGrid(){
        String ps=AlignedImageTest.PS.replace("Width 2 /Height 2 /BitsPerComponent 1","Width 4 /Height 2 /BitsPerComponent 1")
                .replace("[2 0 0 -2 0 2] /Decode [0 1] /DataSource <4080>","[4 0 0 -2 0 2] /Decode [0 1] /DataSource <50a0>");
        var r=vm.render(ps).drawings().getFirst().raster();
        assertEquals(4,r.width());
        assertEquals(64,r.sample(2,0,0));
        assertEquals(255,r.sample(2,0,3));
        assertEquals(0,r.sample(3,0,3));
        assertEquals(20,r.imageToPage().apply(4,0).x());
        assertThrows(IllegalArgumentException.class,()->vm.render(ps.replace("[4 0","[3 0")));
    }
    @Test void unicodeTables(){
        for(int format:List.of(0,6,10,13)){
            var b=ByteBuffer.allocate(274);
            b.putInt(1).putInt(0).putInt(12).putShort((short)format);
            switch(format){
                case 0 -> {b.putShort((short)262);b.put(18+65,(byte)42);}
                case 6 -> b.putShort((short)12).putShort((short)0).putShort((short)65).putShort((short)1).putShort((short)42);
                case 10 -> b.putShort((short)0).putInt(22).putInt(0).putInt(65).putInt(1).putShort((short)42);
                case 13 -> b.putShort((short)0).putInt(28).putInt(0).putInt(1).putInt(65).putInt(68).putInt(42);
                default -> fail();
            }
            int[] ids=new int[256];
            UnicodeCmap.decodeBytes(b.array(),ids);
            assertEquals(42,ids[65]);
            assertEquals(format==13?42:0,ids[66]);
            b.putInt(format>=10?16:14,0);
            assertThrows(IllegalArgumentException.class,()->UnicodeCmap.decodeBytes(b.array(),ids));
        }
    }
}
