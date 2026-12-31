package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic scan lines. PLRM table 3.21, T.4 tables 2–4 and T.6 §2. */
class FaxFilterTest {
    private final Interpreter vm=new Interpreter(300000,new PortableTrueType(),20000,100000,100000,new PortableJpegDecoder());
    private void both(String ps,Object... expected){
        assertEquals(List.of(expected),vm.executeObjects(ps),ps);
        assertEquals(List.of(expected),vm.executeStreaming(ps),ps);
    }
    private void fails(String ps,String error){
        var ex=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(ps));
        assertTrue(ex.getMessage().startsWith(error),ex::getMessage);
    }
    private static String hex(String bits){
        var out=new StringBuilder();
        bits+="0".repeat((-bits.length())&7);
        for(int i=0;i<bits.length();i+=4)out.append(Integer.toHexString(Integer.parseInt(bits.substring(i,i+4),2)));
        return out.toString();
    }
    private static final String EOL="000000000001";
    private void encoded(String params,String input,String bits){
        String expected=hex(bits);
        both("/s "+expected.length()/2+" string def /f s << /Columns 8 "+params+
                " >> /CCITTFaxEncode filter def f <"+input+"> writestring f closefile s <"+expected+"> eq",true);
    }
    @Test void bitExactOneDimensionalRunsAndGroupFourModes(){
        encoded("","ff00","10011"+"00110101"+"000101"+EOL.repeat(6));
        encoded("/K -1","ffff","11"+EOL.repeat(2));
        // Horizontal white(0), black(8), then two aligned vertical changes.
        encoded("/K -1 /BlackIs1 true /EndOfBlock false","ffff","001"+"00110101"+"000101"+"11");
        encoded("/K 2 /EndOfLine true","ffff",EOL+"110011"+EOL+"01"+(EOL+"1").repeat(6));
        encoded("/K 2 /EndOfLine true /EncodedByteAlign true","ffff",
                "0000"+EOL+"11001100"+"0000"+EOL+"01000000"+(EOL+"1").repeat(6));
    }
    @Test void optionalDictionaryAndStreamingTargets(){
        both("""
            /s 100 string def /a s /ASCIIHexEncode filter def
            /f a << /Columns 9 /CloseTarget true /EndOfBlock false >> /CCITTFaxEncode filter def
            f 255 write f flushfile f 255 write f closefile a status s 0 3 getinterval
            """,false,"A0>");
        both("""
            /s 100 string def /f s /CCITTFaxEncode filter def f 216 string writestring f closefile
            s /CCITTFaxDecode filter 217 string readstring exch 216 string eq
            """,false,true);
        assertEquals(List.of(0d,0d,true),new Interpreter(100000).executeObjects("/CCITTFaxEncode /Filter resourcestatus"));
    }
    @Test void rowsAndEobBoundTheStreamWithoutReadingPastTheLastByte(){
        both("""
            /s <9898ab> 0 () /SubFileDecode filter def
            s << /Columns 8 /EncodedByteAlign true /Rows 2 /EndOfBlock false >> /CCITTFaxDecode filter
            3 string readstring exch <ffff> eq s read
            """,false,true,171d,true);
        both("""
            /s <c0040040ab> 0 () /SubFileDecode filter def
            s << /K -1 /Columns 8 /Rows 1 /EndOfBlock true >> /CCITTFaxDecode filter
            3 string readstring exch <ffff> eq s read
            """,false,true,171d,true);
        both("<98> << /Columns 8 /EndOfBlock false >> /CCITTFaxDecode filter 2 string readstring exch <FF> eq",false,true);
    }
    @Test void taggedMixedModeDoesNotDependOnThePositiveKValue(){
        String stream=hex(EOL+"110011"+EOL+"01"+(EOL+"1").repeat(6));
        both("<"+stream+"> << /K 1 /Columns 8 >> /CCITTFaxDecode filter 3 string readstring exch <ffff> eq",false,true);
    }
    @Test void literalEscapesAndGroupFourRowBoundary(){
        // Literal black, white, black, then one white on exit and four coded black pixels.
        String first=hex("000000001111"+"101"+"000000011"+"011"+EOL.repeat(6));
        both("<"+first+"> << /Columns 8 /BlackIs1 true >> /CCITTFaxDecode filter 2 string readstring exch <af> eq",false,true);
        // Two literal words, five whites then two whites and a black, across two 4-pixel lines.
        String second=hex("0000001111"+"000001"+"001"+"00000010"+EOL.repeat(2));
        both("<"+second+"> << /Columns 4 /K -1 /BlackIs1 true >> /CCITTFaxDecode filter 3 string readstring exch <0010> eq",false,true);
    }
    @Test void damagedRowsCanBeReplacedAfterResynchronization(){
        String stream=hex(EOL+"00110101000101"+EOL+"10100"+EOL+"10100"+EOL+"10011"+EOL.repeat(6));
        String ps="<"+stream+"> << /Columns 8 /EndOfLine true ";
        fails(ps+">> /CCITTFaxDecode filter 5 string readstring","ioerror");
        both(ps+"/DamagedRowsBeforeError 2 >> /CCITTFaxDecode filter 5 string readstring exch <0000ffff> eq",false,true);
    }
    @Test void malformedRowsAndResourceLimits(){
        fails("5 string << /Columns 0 >> /CCITTFaxEncode filter","rangecheck");
        fails("5 string << /BlackIs1 1 >> /CCITTFaxEncode filter","typecheck");
        fails("80 string << /Columns 9 >> /CCITTFaxEncode filter dup 0 write closefile","ioerror");
        fails("<98> << /Columns 8 >> /CCITTFaxDecode filter read","ioerror");
        fails("<98> << /Columns 8 /EndOfLine true >> /CCITTFaxDecode filter read","ioerror");
        fails("<98> << /Columns 8 /DamagedRowsBeforeError -1 >> /CCITTFaxDecode filter","rangecheck");
        fails("100 string << /Columns 65535 >> /CCITTFaxEncode filter 16384 string writestring","limitcheck");
    }
    @Test void generatedRowsRoundTripAndMatchTheIndependentStripDecoder() throws Exception {
        var random=new Random(81);
        for(int width:new int[]{1,3,7,8,17,256,2699}){
            int stride=(width+7)/8,rows=12;
            byte[] data=new byte[stride*rows];
            random.nextBytes(data);
            java.util.Arrays.fill(data,0,stride,(byte)0);
            java.util.Arrays.fill(data,stride,2*stride,(byte)255);
            for(int y=1;y<=rows;y++)data[y*stride-1]&=(byte)(255<<(-width&7));
            for(int k:new int[]{-1,0,1,3})for(int flags=0;flags<16;flags++){
                var opt=new FaxCodec.Options(width,k,(flags&1)!=0,(flags&2)!=0,(flags&4)!=0,(flags&8)!=0,rows,0,rows);
                var out=new ByteArrayOutputStream();
                var writer=new FaxCodec.Writer(opt,out::write,n->{});
                for(byte value:data)writer.write(value&255);
                writer.finish();
                var encoded=out.toByteArray();
                var reader=new FaxCodec.Reader(opt,new ByteArrayInputStream(encoded)::read,n->{},encoded.length);
                for(byte value:data)assertEquals(value&255,reader.getAsInt());
                assertEquals(-1,reader.getAsInt());
                if(k<0?opt.eol()||opt.align():!opt.eol())continue;
                var mode=k<0?io.github.carstenartur.document.raster.FaxDecoder.Mode.GROUP4:
                        k==0?io.github.carstenartur.document.raster.FaxDecoder.Mode.GROUP3:
                        io.github.carstenartur.document.raster.FaxDecoder.Mode.MIXED;
                int[] actual=new io.github.carstenartur.document.raster.FaxDecoder(mode).decode(encoded,width,rows,width*rows);
                for(int y=0;y<rows;y++)for(int x=0;x<width;x++)
                    assertEquals(((data[y*stride+x/8]&(128>>>(x&7)))!=0)==opt.blackIsOne(),actual[y*width+x]==0xff000000);
            }
        }
    }
}
