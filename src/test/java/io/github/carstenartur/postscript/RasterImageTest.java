package io.github.carstenartur.postscript;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.Matrix;
import static io.github.carstenartur.postscript.RasterImage.Format;

class RasterImageTest {
    @Test void unsignedSamplesAndIsolation(){
        byte[] bytes={0,127,(byte)255,1,2,3};
        var image=new RasterImage(2,1,Format.RGB8,bytes,Matrix.identity(),2);
        bytes[2]=0;
        assertEquals(255,image.sample(0,0,2));
        image.samples()[2]=0;
        assertEquals(255,image.sample(0,0,2));
        assertEquals(3,image.sample(1,0,2));
        assertThrows(IndexOutOfBoundsException.class,()->image.sample(2,0,0));
    }
    @Test void limitsAndLength(){
        assertThrows(IllegalArgumentException.class,()->new RasterImage(Integer.MAX_VALUE,2,Format.RGB8,new byte[0],Matrix.identity(),Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class,()->new RasterImage(2,2,Format.GRAY8,new byte[4],Matrix.identity(),3));
        assertThrows(IllegalArgumentException.class,()->new RasterImage(2,2,Format.MASK8,new byte[3],Matrix.identity(),4));
    }
}
