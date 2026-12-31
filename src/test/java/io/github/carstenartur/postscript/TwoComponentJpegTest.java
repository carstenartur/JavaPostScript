package io.github.carstenartur.postscript;

import io.github.carstenartur.document.MemoryBudget;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TwoComponentJpegTest {
    // Synthetic T.81 stream. DC categories 0 and 4 use 00 and 01. AC EOB uses 0.
    // Two DC values +8 and -8 encode as 0110000 0101110 followed by two pad bits.
    private static final String HEADER="ffd8ffdb004300"+"01".repeat(64)+
            "ffc0000e080001000902311100421100"+
            "ffc40027000002"+"00".repeat(14)+"0004"+"1001"+"00".repeat(15)+"00";
    private static final String SCAN="ffda000a0231004200003f00";
    private static final String RESTART="ffdd00040001";
    private static final String FRAME=HEADER+RESTART+SCAN+"60bbffd060bbffd9";
    private static byte[] bytes(String hex){return HexFormat.of().parseHex(hex);}

    @Test void restartResetsBothPredictorsAndFrameLeavesFollowingBytes(){
        var source=new ByteArrayInputStream(bytes(FRAME+"76"));
        var image=JpegFrame.read(source::read,1024,18,9);
        assertEquals(2,image.components());
        assertEquals(0x76,source.read());
        for(int transform=-1;transform<=1;transform++)
            assertArrayEquals(bytes("817f".repeat(9)),new PortableJpegDecoder().decode(image.bytes(),9,1,2,transform));
        assertThrows(IllegalArgumentException.class,()->JpegFrame.read(new ByteArrayInputStream(bytes(FRAME))::read,1024,17,9));
    }

    @Test void separateScansMayArriveInReverseFrameOrder(){
        String scan2="ffda0008014200003f005dffd05d";
        String scan1="ffda0008013100003f0061ffd061";
        var data=bytes(HEADER+RESTART+scan2+scan1+"ffd9");
        assertArrayEquals(bytes("817f".repeat(9)),new PortableJpegDecoder().decode(data,9,1,2,-1));
        var inverse=bytes(FRAME.replace(SCAN,"ffda000a0242003100003f00"));
        assertArrayEquals(bytes("7f81".repeat(9)),new PortableJpegDecoder().decode(inverse,9,1,2,-1));
    }

    @Test void filterReturnsExactlyTwoComponentsAtEachPixel(){
        String program="<"+FRAME+"> /DCTDecode filter dup 18 string readstring "+
                "3 -1 roll read not 3 1 roll exch <"+"817f".repeat(9)+"> eq and and";
        for(int level=2;level<=3;level++){
            var vm=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,new PortableJpegDecoder())
                    .withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(true),vm.executeObjects(program));
            assertEquals(List.of(true),vm.executeStreaming(program));
        }
    }

    private static byte[] encode(byte[] samples,int[] horizontal,int[] vertical){
        var out=new ByteArrayOutputStream();
        int[] q=new int[64];
        Arrays.fill(q,1);
        var encoder=new DctEncoder(out::write,()->{},23,17,0,horizontal,vertical,new int[][]{q},new int[0][]);
        for(byte sample:samples)encoder.write(sample&255);
        encoder.finish();
        return out.toByteArray();
    }

    @Test void partialBlocksAndAcCoefficientsAgreeWithIndependentJdkReader() throws Exception {
        byte[] source=new byte[23*17*2];
        new Random(491).nextBytes(source);
        byte[] compressed=encode(source,new int[]{1,1},new int[]{1,1});
        byte[] actual=new PortableJpegDecoder().decode(compressed,23,17,2,0);
        var reader=ImageIO.getImageReadersByFormatName("JPEG").next();
        try(var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(compressed))){
            reader.setInput(stream);
            var expected=reader.readRaster(0,null);
            for(int i=0;i<actual.length;i++){
                assertEquals(source[i]&255,actual[i]&255,1);
                assertEquals(expected.getSample(i/2%23,i/46,i%2),actual[i]&255,2);
            }
        }finally{reader.dispose();}
    }

    @Test void independentlySampledPlanesExpandToTheOutputGrid(){
        byte[] source=new byte[23*17*2];
        for(int y=0;y<17;y++)for(int x=0;x<23;x++){
            source[2*(23*y+x)]=(byte)(20+x*5+y);
            source[2*(23*y+x)+1]=(byte)(128+4*(x/2)+3*(y/2));
        }
        byte[] compressed=encode(source,new int[]{2,1},new int[]{2,1});
        byte[] actual=new PortableJpegDecoder().decode(compressed,23,17,2,0);
        for(int i=0;i<actual.length;i++)assertEquals(source[i]&255,actual[i]&255,1);
    }

    @Test void unequalFactorsUsePixelCentresAtFractionalSamplingRatios(){
        byte[] source=new byte[23*17*2];
        for(int y=0;y<17;y++)for(int x=0;x<23;x++){
            source[2*(23*y+x)]=(byte)(20+x+4*(y/2));
            source[2*(23*y+x)+1]=(byte)(128+4*(x/3)+3*y);
        }
        byte[] compressed=encode(source,new int[]{3,2},new int[]{1,2});
        byte[] actual=new PortableJpegDecoder().decode(compressed,23,17,2,0);
        for(int i=0;i<actual.length;i++)assertEquals(source[i]&255,actual[i]&255,1);
    }

    @Test void shortInputsFailInsideTheCodecAndReleaseTheirLease(){
        var budget=new MemoryBudget(65536);
        var decoder=new PortableJpegDecoder(budget);
        byte[] complete=bytes(FRAME);
        for(int size=0;size<complete.length;size++){
            byte[] partial=Arrays.copyOf(complete,size);
            var error=assertThrows(IllegalArgumentException.class,()->decoder.decode(partial,9,1,2,0));
            assertTrue(error.getMessage().startsWith("ioerror"));
            assertEquals(0,budget.used());
        }
        assertArrayEquals(bytes("817f".repeat(9)),decoder.decode(complete,9,1,2,0));
        assertEquals(0,budget.used());
    }

    @Test void invalidStreamsCannotLeaveAReservationOrPartialOutput(){
        var budget=new MemoryBudget(65536);
        var decoder=new PortableJpegDecoder(budget);
        for(String invalid:List.of(FRAME.replace("ffd0","ffd1"),FRAME.replace("60bb","60b8"),
                FRAME.replace("ffc000","ffc200"),FRAME.replace("4200003f","3100003f"),
                FRAME.replace("311100","310100"),FRAME.replace("311100","314400"),
                FRAME.replace("00430001","00430000"),FRAME.replace("ffda000a","ffda0009"),
                FRAME.replace("ffc40027000002","ffc40027000004"),FRAME.replace("ffd9",""))){
            var error=assertThrows(IllegalArgumentException.class,()->decoder.decode(bytes(invalid),9,1,2,-1));
            assertTrue(error.getMessage().startsWith("ioerror"));
            assertEquals(0,budget.used());
        }
        assertThrows(IllegalArgumentException.class,()->decoder.decode(bytes(FRAME),65535,65535,2,-1));
        var small=new PortableJpegDecoder(new MemoryBudget(128));
        var ex=assertThrows(IllegalArgumentException.class,()->small.decode(bytes(FRAME),9,1,2,-1));
        assertTrue(ex.getMessage().startsWith("limitcheck"));
    }
}
