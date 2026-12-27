package io.github.carstenartur.postscript;

import java.io.ByteArrayOutputStream;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.DeflaterOutputStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InterpreterFastPathTest {
    private final Interpreter vm=new Interpreter(100000);

    @Test void commandLookupTracksShadowingWritesAndRestore(){
        var source="""
            /x 1 def /runX {x} def runX
            /scope 2 dict def scope begin runX /x 2 def runX
            scope /x 3 put runX /x 4 store runX scope /x undef runX end
            save /x 5 def runX exch restore runX
            userdict /x 6 put runX
            2 dict begin /x 7 def runX cleardictstack runX
            """;
        var expected=List.of(1d,1d,2d,3d,4d,1d,5d,1d,6d,7d,6d);
        assertEquals(expected,vm.execute(source));
        assertEquals(expected,vm.executeStreaming(source));
    }
    @Test void commandCacheDoesNotBindNamesOrConfuseHashCollisions(){
        assertEquals(List.of(1d,2d,1d,3d,4d,5d),vm.execute("""
            /Aa 1 def /BB 2 def Aa BB Aa
            /p {add} def 1 2 p /add {pop pop 4} def 1 2 p
            userdict /add undef 2 3 p
            """));
    }
    @Test void handlerCacheFollowsInstallationAndUndo(){
        assertEquals(List.of(1d,0d,99d),vm.execute("""
            1 2 add pop save errordict /undefinedresult {pop 99} put
            1 0 div 4 -1 roll restore
            """));
        assertThrows(IllegalArgumentException.class,()->vm.execute("""
            save errordict /undefinedresult {pop 1} put 1 2 add pop restore 1 0 div
            """));
    }
    @Test void overlappingStringCopyUsesTheOriginalBytes(){
        assertEquals(List.of("aabcde"),vm.executeObjects("/s (abcdef) def s 1 s 0 5 getinterval putinterval s"));
    }
    @Test void runsContinueAcrossStringIntervalsAndExactImageBoundaries(){
        assertEquals(List.of("..AAAA..","AAAB",false,42d),vm.executeStreaming("""
            /src <fa41004280> /RunLengthDecode filter def
            /s (........) def src s 2 4 getinterval readstring pop pop s
            src 6 string readstring pop src read 42
            """));
        var result=vm.renderStreaming("7 1 8 [1 0 0 1 0 0] currentfile /RunLengthDecode filter image\n\u00faA\u0080 0 0 3 3 rectfill");
        assertEquals(2,result.drawings().size());
        assertArrayEquals(new byte[]{65,65,65,65,65,65,65},result.drawings().getFirst().raster().samples());
    }
    @Test void flatePreservesLookaheadAcrossSmallReads()throws Exception{
        var compressed=new ByteArrayOutputStream();
        try(var stream=new DeflaterOutputStream(compressed)){stream.write("abc".repeat(4000).getBytes(java.nio.charset.StandardCharsets.US_ASCII));}
        String ps="/f <"+HexFormat.of().formatHex(compressed.toByteArray())+"> /FlateDecode filter def ";
        assertEquals(List.of("ab",true,"c"+"abc".repeat(3999),false,false),
                vm.executeStreaming(ps+"f 2 string readstring f 12000 string readstring f read"));
    }
    @Test void bufferedRunStillChargesTheConsumerAndDecoder(){
        String source="<814180> /RunLengthDecode filter 128 string readstring";
        assertThrows(IllegalArgumentException.class,()->new Interpreter(393).executeStreaming(source));
        assertEquals(List.of("A".repeat(128),true),new Interpreter(394).executeStreaming(source));
    }
    @Test void narrowBitmapDiscardsEachRowsPadding(){
        var page=vm.renderStreaming("5 2 1 [1 0 0 1 0 0] <aff7> image");
        assertArrayEquals(new byte[]{-1,0,-1,0,-1,-1,-1,-1,-1,0},page.drawings().getFirst().raster().samples());
    }
    @Test void shortDecimalsRoundExactly(){
        for(String text:List.of("-0","-.0","+7.",".1345","999999999999999","1.0E-9","-95244.1234","1.234567890123456789")){
            assertEquals(Double.doubleToLongBits(Double.parseDouble(text)),Double.doubleToLongBits(PsNumbers.parse(text)),text);
        }
    }
    @Test void chainedFilterKeepsItsLookaheadAfterAStringView(){
        var values=vm.executeStreaming("""
            /f (87cURD_*#TDfTZ\\)+T~>) /ASCII85Decode filter def
            /s (------) def f s 1 4 getinterval readstring pop pop s
            f read pop f 20 string readstring f read
            """);
        assertEquals(List.of("-Hell-",111d,", world!",false,false),values);
    }
    @Test void invertedImageDecodeRoundsIntermediateValues(){
        var page=vm.renderStreaming("""
            << /ImageType 1 /Width 3 /Height 1 /BitsPerComponent 8
               /ImageMatrix [1 0 0 1 0 0] /DataSource <020080ff80> /RunLengthDecode filter
               /Decode [1 0] >> image
            """);
        assertArrayEquals(new byte[]{-1,127,0},page.drawings().getFirst().raster().samples());
    }
    @Test void repeatedWritesDoNotAccumulateDuplicateSlots(){
        var source="0 1 1 1000 {/x exch def x add} for 1 dict begin /x 0 def x end x";
        assertEquals(List.of(500500d,0d,1000d),vm.execute(source));
    }
}
