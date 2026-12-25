package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DCmykColorTransform;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CmykTransformTest {
    private final Interpreter i=new Interpreter(1000,(name,text)->new GraphicsModel.Point(0,0),10000,1000,1000,null,
            (c,m,y,k)->new GraphicsModel.Color(c,m,y));
    @Test void pathsAndQueries(){
        assertEquals(new GraphicsModel.Color(.25,.5,.75),i.render(".25 .5 .75 1 setcmykcolor 0 0 10 10 rectfill").drawings().getFirst().color());
        assertEquals(List.of(.25,.5,.75,1.),i.execute(".25 .5 .75 1 setcmykcolor currentcmykcolor"));
    }
    @Test void rasterUsesSameTransform(){
        var raster=i.render("1 1 8 [1 0 0 -1 0 1] <4080C0FF> false 4 colorimage").drawings().getFirst().raster();
        assertEquals(RasterImage.Format.RGB8,raster.format());
        assertArrayEquals(new byte[]{64,(byte)128,(byte)192},raster.samples());
    }
    @Test void wrongProfile(){
        assertThrows(IllegalArgumentException.class,()->new Java2DCmykColorTransform(ICC_Profile.getInstance(ColorSpace.CS_sRGB)));
    }
}
