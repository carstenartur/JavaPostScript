package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RasterStreamTest {
    @Test void hexPairsRespectInputAndExecutionLimits(){
        var input=(" ".repeat(8191)+"fF01a b!").getBytes(StandardCharsets.US_ASCII);
        var cursor=Lexer.Cursor.fromStream(new ByteArrayInputStream(input),100,9000);
        var result=new PsString(3);
        int[] ticks={0};
        assertEquals(3,cursor.readHexInto(result,()->ticks[0]++));
        assertEquals(input.length-1,ticks[0]);
        assertEquals('!',cursor.readByte());
        byte[] bytes=new byte[3];
        result.copyTo(0,bytes,0,3);
        assertArrayEquals(new byte[]{-1,1,(byte)0xab},bytes);
        var limited=Lexer.Cursor.fromStream(new ByteArrayInputStream(new byte[]{'0','1','2','3'}),10,10);
        assertThrows(IllegalArgumentException.class,()->limited.readHexInto(result,()->{
            if(++ticks[0]==input.length+3)throw new IllegalArgumentException("limit");
        }));
        assertEquals(3,limited.position());
    }

    @Test void sampledColorsMatchUncachedConversion(){
        var random=new Random(531);
        byte[] grid=new byte[48],samples=new byte[32768];
        random.nextBytes(grid);
        random.nextBytes(samples);
        java.util.Arrays.fill(samples,0,4096,(byte)0);
        System.arraycopy(samples,4096,samples,16384,12288);
        var transform=new SampledCmykTransform(2,grid);
        int[] calls={0};
        var expected=decode(samples,(c,m,y,k)->{calls[0]++;return transform.toRgb(c,m,y,k);});
        assertEquals(samples.length/4,calls[0]);
        assertArrayEquals(expected,decode(samples,transform));
    }

    private static byte[] decode(byte[] samples,CmykColorTransform transform){
        int[] ticks={0};
        var decoder=new ColorImageDecoder(100000,100000,100000,transform,()->ticks[0]++);
        var matrix=GraphicsModel.Matrix.identity();
        var input=new ByteArrayInputStream(samples);
        var image=decoder.decode(4,"DeviceCMYK",null,null,128,64,8,matrix,matrix,
                List.of(input::read),false,new double[]{0,1,1,0,0,1,0,1},null,false);
        assertEquals(5*128*64,ticks[0]);
        return image.samples();
    }
}
