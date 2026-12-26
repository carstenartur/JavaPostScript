package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsModel.Matrix;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SampledTransformTest {
    @Test void affineInverseIncludesTranslationAndRejectsSingularMatrices(){
        var m=new Matrix(2,-1,3,4,7,-9);
        var point=m.apply(-3,6);
        var result=m.inverse().apply(point.x(),point.y());
        assertEquals(-3,result.x(),1e-12);
        assertEquals(6,result.y(),1e-12);
        for(double scale:new double[]{0,Double.NaN,Double.POSITIVE_INFINITY}){
            var invalid=new Matrix(scale,0,0,1,0,0);
            assertEquals("undefinedresult",assertThrows(IllegalArgumentException.class,invalid::inverse).getMessage());
        }
    }

    @Test void unsignedSamplesAndChannelOffsetsAgreeAcrossDimensions(){
        var unit=List.of(0d,1d);
        var axes=List.of(0d,1d,0d,1d);
        byte[] samples={0,-1,-128,1};
        var line=new ContinuousShading.Sampled(unit,axes,2,8,unit,axes,samples);
        var grid=new ContinuousShading.SampledGrid(axes,axes,2,2,8,axes,axes,
                new byte[]{0,-1,-128,1, 1,2,3,4});
        for(int channel=0;channel<2;channel++){
            for(double x:new double[]{0,0.5,1}){
                assertEquals(line.component(x,channel),grid.component(x,0,channel));
            }
        }
        assertEquals(128/255d,line.component(1,0));
        assertEquals(1,line.component(0,1));
        assertEquals(4/255d,grid.component(1,1,1));
        var packed=new ContinuousShading.Sampled(unit,unit,2,12,unit,unit,new byte[]{0x12,0x3a,(byte)0xbc});
        assertEquals(0xabc/4095d,packed.component(1,0));
    }
}
