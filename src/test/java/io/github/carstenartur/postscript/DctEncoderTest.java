package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic samples, PLRM Table 3.22 and ITU-T T.81 Annex F. */
class DctEncoderTest {
    private static final String ONE="/Columns 1 /Rows 1 /Colors 1 ";
    private static final String SINGLE="<01"+"00".repeat(16)+">";
    private byte[] encode(int width,int height,int colors,String options,byte[] pixels){
        var files=new VirtualFileSystem(Map.of(),Set.of("out"),65536);
        var vm=new Interpreter(500_000,new PortableTrueType(),500_000,20_000,20_000,null,null,files);
        int middle=pixels.length/2;
        var hex=HexFormat.of();
        vm.executeStreaming("/f (out) (w) file << /CloseTarget true /Columns "+width+" /Rows "+height+
                " /Colors "+colors+" "+options+" >> /DCTEncode filter def "+
                "f <"+hex.formatHex(pixels,0,middle)+"> writestring f flushfile "+
                "f <"+hex.formatHex(pixels,middle,pixels.length)+"> writestring f closefile");
        return files.output("out");
    }
    private static void near(byte[] expected,byte[] actual,int tolerance){
        assertEquals(expected.length,actual.length);
        for(int i=0;i<actual.length;i++)assertEquals(expected[i]&255,actual[i]&255,tolerance,"sample "+i);
    }
    @Test void constantBlockAndFilterChain(){
        String program="/s 1024 string def /DCTEncode /Filter resourcestatus { pop pop true } { false } ifelse "+
                "s << "+ONE+">> /DCTEncode filter dup 128 write closefile "+
                "s /DCTDecode filter dup read pop exch read not";
        var vm=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,new PortableJpegDecoder());
        assertEquals(List.of(true,128d,true),vm.executeStreaming(program));
        assertEquals(List.of(true,128d,true),vm.executeObjects(program));
        // Level shift leaves DC category 0 (0000) and EOB (00000000), followed by four 1 bits.
        byte[] jpeg=encode(1,1,1,"",new byte[]{(byte)128});
        assertEquals("000fffd9",HexFormat.of().formatHex(jpeg,jpeg.length-4,jpeg.length));
    }
    @Test void bothColorTransformsAndPartialBlocks(){
        for(int colors:new int[]{1,3,4})for(int transform=0;transform<2;transform++){
            byte[] data=new byte[13*19*colors];
            new Random(colors).nextBytes(data);
            byte[] jpeg=encode(13,19,colors,"/QFactor 0 /ColorTransform "+transform,data);
            assertEquals(colors<3?0:transform*(colors-2),jpeg[17]);
            near(data,new PortableJpegDecoder().decode(jpeg,13,19,colors,-1),transform==0?1:4);
        }
    }
    @Test void independentReaderAcceptsOneToFourComponents() throws IOException {
        for(int colors=1;colors<=4;colors++){
            byte[] data=new byte[17*18*colors];
            new Random(100+colors).nextBytes(data);
            byte[] jpeg=encode(17,18,colors,"/ColorTransform 0 /QFactor 0",data);
            var reader=ImageIO.getImageReadersByFormatName("JPEG").next();
            try(var source=new MemoryCacheImageInputStream(new ByteArrayInputStream(jpeg))){
                reader.setInput(source);
                var raster=reader.readRaster(0,null);
                assertEquals(colors,raster.getNumBands());
                for(int y=0;y<18;y++)for(int x=0;x<17;x++)for(int c=0;c<colors;c++)
                    assertEquals(data[(y*17+x)*colors+c]&255,raster.getSample(x,y,c),2);
            }finally{reader.dispose();}
        }
    }
    @Test void stuffedEntropyAndDefaultTransformInteroperate() throws IOException {
        byte[] rgb=new byte[33*27*3];
        new Random(83).nextBytes(rgb);
        byte[] jpeg=encode(33,27,3,"/QFactor 0",rgb);
        boolean stuffed=false;
        for(int i=1;i<jpeg.length;i++)if(jpeg[i-1]==-1&&jpeg[i]==0)stuffed=true;
        assertTrue(stuffed);
        var image=ImageIO.read(new ByteArrayInputStream(jpeg));
        for(int y=0;y<27;y++)for(int x=0;x<33;x++)for(int c=0;c<3;c++)
            assertEquals(rgb[(y*33+x)*3+c]&255,image.getRGB(x,y)>>>(16-8*c)&255,5);
    }
    @Test void samplingAndQuantizationTables(){
        byte[] pixels=new byte[23*17*3];
        for(int i=0;i<pixels.length;i+=3){pixels[i]=33;pixels[i+1]=61;pixels[i+2]=(byte)182;}
        for(String factors:List.of("/HSamples [2 1 1] /VSamples <020101>","/HSamples [3 2 1]")){
            String options=factors+" /QuantTables [<"+"08".repeat(64)+"> dup dup] /QFactor .5";
            byte[] jpeg=encode(23,17,3,options,pixels);
            assertEquals(1,jpeg[17]);
            assertEquals(4,jpeg[23]);
            near(pixels,new PortableJpegDecoder().decode(jpeg,23,17,3,-1),2);
        }
        byte[] white={(byte)255};
        assertEquals(255,encode(1,1,1,"/QFactor 1000000",white)[23]&255);
    }
    @Test void customCanonicalCodesAndInvalidEntries(){
        String tables="/HuffTables ["+SINGLE+" dup]";
        byte[] jpeg=encode(1,1,1,tables,new byte[]{(byte)128});
        assertEquals("3fffd9",HexFormat.of().formatHex(jpeg,jpeg.length-3,jpeg.length));
        assertArrayEquals(new byte[]{(byte)128},new PortableJpegDecoder().decode(jpeg,1,1,1,-1));
        fails(ONE+tables,"dup 129 write closefile","ioerror");
        fails(ONE+"/HuffTables ["+SINGLE+" <02"+"00".repeat(16)+"01>]","","rangecheck");
        fails(ONE+"/QuantTables [<FF>]","","rangecheck");
    }
    private void fails(String options,String body,String error){
        var vm=new Interpreter(50_000);
        var failure=assertThrows(IllegalArgumentException.class,()->vm.executeStreaming(
                "1024 string << "+options+" >> /DCTEncode filter "+body));
        assertTrue(failure.getMessage().startsWith(error),failure::getMessage);
    }
    @Test void boundsAndExactByteCount(){
        fails(ONE,"closefile","ioerror");
        fails(ONE,"dup 0 write 0 write","ioerror");
        fails(ONE+"/ColorTransform 2","","rangecheck");
        fails(ONE+"/QFactor -1","","rangecheck");
        fails(ONE+"/QFactor 1000001","","rangecheck");
        fails(ONE+"/QuantTables [64 string noaccess]","","invalidaccess");
        fails(ONE+"/HuffTables [<FF> <AB>]","","rangecheck");
        fails(ONE+"/HSamples [4] /VSamples [3]","","rangecheck");
        fails(ONE+"/HSamples [1.5]","","typecheck");
        fails("/Columns 1 /Rows 1","","typecheck");
        fails("/Columns 65535 /Rows 65535 /Colors 4","","limitcheck");
    }
}
