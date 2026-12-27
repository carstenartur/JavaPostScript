package io.github.carstenartur.postscript;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DictionaryImageTest {
    private final Interpreter i=new Interpreter(1000);
    private byte[] samples(String s){return i.renderStreaming(s).drawings().getFirst().raster().samples();}
    private static String image(String params){return "<< /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 8 /ImageMatrix [2 0 0 -1 0 1] "+params+" >> image";}
    @Test void decodeAndFilter(){
        assertArrayEquals(new byte[]{(byte)255,0},samples(image("/Decode [1 0] /DataSource (00FF>) /ASCIIHexDecode filter")));
        assertArrayEquals(new byte[]{0,85,0,(byte)255,0,(byte)255},samples("/DeviceRGB setcolorspace "+image("/Decode [0 1 0 1 1 0] /DataSource <0055FFFF0000>")));
    }
    @Test void multipleSourceRows(){
        byte[] expected={(byte)255,0,0,0,0,(byte)255};
        assertArrayEquals(expected,samples("2 1 8 [2 0 0 -1 0 1] <FF00> <0000> <00FF> true 3 colorimage"));
        assertArrayEquals(expected,samples("/DeviceRGB setcolorspace "+image("/Decode [0 1 0 1 0 1] /MultipleDataSources true /DataSource [<FF00> <0000> <00FF>]")));
        assertArrayEquals(expected,samples("2 1 1 [2 0 0 -1 0 1] <80> <00> <40> true 3 colorimage"));
    }
    @Test void planarChunksCanCrossRowBoundaries(){
        assertArrayEquals(new byte[]{1,5,9,2,6,9,3,7,9,4,8,9},
                samples("2 2 8 [2 0 0 -2 0 2] <01020304> <05060708> {<090909>} true 3 colorimage"));
        assertThrows(IllegalArgumentException.class,()->samples(
                "2 2 8 [2 0 0 -2 0 2] <010203> <05060708> <09090909> true 3 colorimage"));
    }
    @Test void planarCopyStillChargesEverySample(){
        var limited=new Interpreter(100);
        var ex=assertThrows(IllegalArgumentException.class,()->limited.renderStreaming(
                "32 1 8 [32 0 0 -1 0 1] 32 string 32 string 32 string true 3 colorimage"));
        assertTrue(ex.getMessage().contains("execution limit"));
    }
    @Test void maskDictionary(){
        assertArrayEquals(new byte[]{0,(byte)255},samples("<< /ImageType 1 /Width 2 /Height 1 /BitsPerComponent 1 /ImageMatrix [2 0 0 -1 0 1] /Decode [0 1] /DataSource <80> >> imagemask"));
    }
    @Test void rejectedVariants(){
        assertThrows(IllegalArgumentException.class,()->samples(image("/Decode [0] /DataSource <00FF>")));
        assertThrows(IllegalArgumentException.class,()->samples(image("/Decode [0 1] /DataSource <00>")));
        assertThrows(IllegalArgumentException.class,()->samples(image("/Decode [0 1] /DataSource <00FF> /Interpolate 1")));
    }
}
