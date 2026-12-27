package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.ContinuousShading.Sampled;
import io.github.carstenartur.postscript.ContinuousShading.SampledGrid;
import io.github.carstenartur.postscript.GraphicsModel.Matrix;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShadingBoundsTest {
    private static final List<Double> UNIT=List.of(0d,1d);
    private static final List<Double> XY=List.of(0d,1d,0d,1d);

    @Test void gradientRootsRespectExtensionAndRadius(){
        var f=new ContinuousShading.Sampled(UNIT,UNIT,2,8,UNIT,UNIT,new byte[]{0,-1});
        var ring=new ContinuousShading(3,"DeviceGray",List.of(0d,0d,2d,0d,0d,6d),
                UNIT,true,false,f,Matrix.identity());
        assertEquals(-.25,ring.parameter(1,0));
        assertEquals(.75,ring.parameter(3,4));
        assertTrue(Double.isNaN(ring.parameter(7,0)));
        var axial=new ContinuousShading(2,"DeviceGray",List.of(1d,2d,4d,6d),
                UNIT,false,true,f,Matrix.identity());
        assertEquals(.5,axial.parameter(2.5,4));
        assertTrue(Double.isNaN(axial.parameter(-2,-2)));
        assertEquals(2,axial.parameter(7,10));
    }

    @Test void sampleDataIsDefensivelyCopied(){
        byte[] source={0,-1,5};
        var f=new Sampled(UNIT,UNIT,2,8,UNIT,UNIT,source);
        source[1]=0;
        f.data()[1]=0;
        assertEquals(1,f.component(1,0));
        for(int bits:new int[]{1,2,4,8,12,16,24,32}){
            byte[] max=new byte[(bits+7)/8];
            java.util.Arrays.fill(max,(byte)-1);
            assertEquals(1,new Sampled(UNIT,UNIT,1,bits,UNIT,UNIT,max).component(0,0));
        }
    }

    @Test void malformedSamplesFailAtConstruction(){
        byte[] bytes=new byte[4];
        assertThrows(IllegalArgumentException.class,()->new Sampled(UNIT,UNIT,0,8,UNIT,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new Sampled(XY,UNIT,1,8,UNIT,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new Sampled(UNIT,UNIT,1,8,XY,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new Sampled(UNIT,UNIT,1,3,UNIT,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new Sampled(UNIT,List.of(),1,8,UNIT,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new Sampled(UNIT,List.of(1d),1,8,UNIT,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new Sampled(UNIT,XY,1,8,UNIT,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new Sampled(UNIT,UNIT,3,12,UNIT,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new SampledGrid(XY,UNIT,Integer.MAX_VALUE,Integer.MAX_VALUE,32,XY,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new SampledGrid(XY,UNIT,1,0,8,XY,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new SampledGrid(UNIT,UNIT,1,1,8,XY,UNIT,bytes));
        assertThrows(IllegalArgumentException.class,()->new SampledGrid(XY,UNIT,1,1,8,UNIT,UNIT,bytes));
    }

    @Test void patchBudgetPrecedesTessellation(){
        var patch=new PatchShading.Patch(List.of(),List.of());
        var shade=new PatchShading(6,"DeviceGray",List.of(patch),null,Matrix.identity(),null);
        for(int size:new int[]{-1,0,2,Integer.MAX_VALUE}){
            var ex=assertThrows(IllegalArgumentException.class,()->shade.raster(0,0,1,1,size,2,1));
            assertEquals("limitcheck: mesh raster",ex.getMessage());
        }
    }

    @Test void flatCoonsAndTensorPatchesAgree(){
        String boundary="0 0 0 1 0 2 0 3 1 3 2 3 3 3 3 2 3 1 3 0 2 0 1 0 ";
        int[] reference=null;
        for(int type:new int[]{6,7}){
            String interior=type==7?"1 1 1 2 2 2 2 1 ":"";
            String ps="<< /ShadingType "+type+" /ColorSpace /DeviceGray /DataSource [0 "+boundary+interior+"0 0 1 1] >> shfill";
            var page=new Interpreter(10000).render(ps);
            var shade=assertInstanceOf(PatchShading.class,page.drawings().getFirst().shading());
            assertEquals(List.of(0d,3d,0d,3d,0d,1d),shade.decode());
            var image=shade.raster(0,0,3,3,12,12,144);
            var pixels=new int[144];
            image.copyArgb(pixels,0);
            assertEquals(255,image.sample(0,0,3));
            assertTrue(image.sample(0,0,0)<image.sample(11,0,0));
            if(reference!=null)assertArrayEquals(reference,pixels);
            reference=pixels;
        }
    }
}
