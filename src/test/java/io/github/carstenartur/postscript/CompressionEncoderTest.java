package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.zip.InflaterInputStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Synthetic vectors from PLRM 3rd ed., Tables 3.17–3.20, and RFCs 1950, 1951, 2083. */
class CompressionEncoderTest {
    private final Interpreter vm=new Interpreter(500_000);

    private void both(String program){
        assertEquals(List.of(true),vm.executeObjects(program));
        assertEquals(List.of(true),vm.executeStreaming(program));
    }
    private void fails(String program,String error){
        var failure=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(program));
        assertTrue(failure.getMessage().startsWith(error),failure::getMessage);
    }
    private void roundTrip(String codec,String params,byte[] input){
        String source="/data <"+HexFormat.of().formatHex(input)+"> def /s "+(128+input.length*3)+" string def ";
        both(source+"/p << "+params+" >> def s p /"+codec+"Encode filter dup data writestring closefile "+
                "s p /"+codec+"Decode filter data length 1 add string readstring not exch data eq and");
    }

    @Test void lzwUsesClearAndPaddedEodAndRecognizesRepeatedPairs(){
        both("/s 3 string def s /LZWEncode filter closefile s <804040> eq");
        // AAA yields CLEAR, A, AA, EOD (256, 65, 258, 257), packed as 36 bits.
        both("/s 5 string def s /LZWEncode filter dup (AAA) writestring closefile s <8010605010> eq");
    }
    @Test void lzwWidensEvenBeforeEodAndResetsFullTables(){
        for(int early:new int[]{0,1}){
            String params="/EarlyChange "+early;
            byte[] boundary=new byte[255-early];
            for(int i=0;i<boundary.length;i++)boundary[i]=(byte)i;
            roundTrip("LZW",params,boundary);
            byte[] random=new byte[12000];
            new Random(715).nextBytes(random);
            roundTrip("LZW",params,random);
        }
    }
    @Test void bothCodecsPreservePackedRowsAndAllPngFilters(){
        for(int bits:new int[]{1,2,4,8}){
            byte[] data=new byte[5*((bits*3*7+7)/8)];
            new Random(bits).nextBytes(data);
            for(String codec:List.of("LZW","Flate")){
                for(int predictor:new int[]{2,10,11,12,13,14,15})
                    roundTrip(codec,"/Columns 7 /Colors 3 /BitsPerComponent "+bits+" /Predictor "+predictor,data);
            }
        }
    }
    @Test void flushContinuesTheStreamAndCloseTargetFinishesTheChain(){
        for(String codec:List.of("LZW","Flate")){
            both("/s 80 string def /outer s /ASCIIHexEncode filter def /f outer << /CloseTarget true >> /"+
                 codec+"Encode filter def f flushfile f (ab) writestring f flushfile f flushfile f (cde) writestring f closefile "+
                 "outer status not s /ASCIIHexDecode filter /"+codec+
                 "Decode filter 6 string readstring not exch (abcde) eq and and");
        }
    }
    private byte[] flate(String input,String options) throws IOException {
        var fs=new VirtualFileSystem(Map.of(),Set.of("out"),4096);
        var interpreter=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,null,fs);
        interpreter.executeStreaming("(out) (w) file << /CloseTarget true "+options+
                " >> /FlateEncode filter dup <"+input+"> writestring closefile");
        try(var stream=new InflaterInputStream(new ByteArrayInputStream(fs.output("out")))){
            return stream.readAllBytes();
        }
    }
    @Test void flateIncludesACompleteZlibStreamAndPredictor15ChoosesPerRow() throws IOException {
        assertArrayEquals(new byte[0],flate("","/Effort 0"));
        assertArrayEquals(HexFormat.of().parseHex("01400101010200000000"),
                flate("4041424340414243","/Columns 4 /Predictor 15 /Effort 9"));
        assertArrayEquals(HexFormat.of().parseHex("135d"),flate("149d","/Predictor 2 /Columns 3 /BitsPerComponent 4"));
        both("/s 80 string def s /FlateEncode filter dup 10000 string writestring closefile "+
             "s /FlateDecode filter 10001 string readstring not exch length 10000 eq and");
    }
    @Test void parametersStorageAndIncompleteRowsFailExplicitly(){
        for(String param:List.of("/EarlyChange 2","/UnitLength 7","/LowBitFirst true","/Predictor 3",
                                "/BitsPerComponent 16","/Colors 0","/Columns -1"))
            fails("50 string << "+param+" >> /LZWEncode filter","rangecheck");
        fails("5 string << /Effort 10 >> /FlateEncode filter","rangecheck");
        fails("5 string << /Effort false >> /FlateEncode filter","typecheck");
        fails("5 string << /Predictor 2 /Colors 2147483647 /Columns 2147483647 >> /FlateEncode filter","limitcheck");
        fails("50 string << /Predictor 2 /Columns 3 >> /LZWEncode filter dup 1 write closefile","ioerror");
        fails("1 string /FlateEncode filter closefile","ioerror");
    }
}
