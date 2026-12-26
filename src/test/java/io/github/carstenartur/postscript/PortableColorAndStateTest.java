package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PortableColorAndStateTest {
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType());
    @Test void randomSequenceAndSaveBoundary(){
        assertEquals(List.of(1d,16807d,282475249d,1622650073d),vm.execute("0 srand rrand rand rand rand"));
        assertEquals(List.of(2d,33614d,3d,2147483646d),vm.execute("-1 srand rrand rand -2147483648 srand rrand 2147483647 srand rrand"));
        assertEquals(List.of(false,false,2d,17d),vm.executeObjects("save true setpacking true setglobal 4 setobjectformat 17 srand restore currentpacking currentglobal currentobjectformat rrand"));
        assertEquals(List.of(true,3d,false,2d),vm.executeObjects("save true setpacking 3 setobjectformat save false setpacking 1 setobjectformat restore currentpacking currentobjectformat 3 -1 roll restore currentpacking currentobjectformat"));
    }
    @Test void scannerUsesCurrentObjectFormat(){
        String high=String.valueOf((char)136);
        assertEquals(List.of(7d,4d),vm.executeStreaming("save 0 setobjectformat /A"+high+"B 7 def A"+high+"B exch restore "+high+(char)4));
        assertEquals(List.of(3d),vm.execute("0 setobjectformat (A\\210B) token pop 16 string cvs length exch pop"));
    }
    @Test void segmentedCidMap(){
        String ps=ExtendedOperatorsTest.cidFont()+"/F /Identity-H [/CID] composefont 10 scalefont setfont 0 0 moveto <0001> show";
        var expected=vm.render(ps);
        for(String map:List.of("[<0000> <0001>]","[<00> <0000> <01>]","[<> <00000001>]"))
            assertEquals(expected,vm.render(ps.replace("<0001> /GDBytes 1",map+" /GDBytes 2")));
        for(String map:List.of("[<000000>]","[<0000> 1]","[<00000001> noaccess]"))
            assertThrows(IllegalArgumentException.class,()->vm.render(ps.replace("<0001> /GDBytes 1",map+" /GDBytes 2")));
    }
    @Test void independentInterpolation(){
        String ps=AlignedImageTest.PS.replace("/MaskDict <<","/MaskDict << /Interpolate true ");
        var image=vm.render(ps).drawings().getFirst().raster();
        assertEquals(20,image.width());
        assertEquals(255,image.sample(0,0,3));
        assertEquals(140,image.sample(9,0,3));
        assertEquals(115,image.sample(10,0,3));
        assertEquals(0,image.sample(9,0,0));
        assertEquals(64,image.sample(10,0,0));
        var smooth=vm.render(ps.replace("/DataDict <<","/DataDict << /Interpolate true ")).drawings().getFirst().raster();
        assertEquals(29,smooth.sample(9,0,0));
        assertTrue(smooth.interpolate());
        assertThrows(IllegalArgumentException.class,()->vm.render(ps.replace("20 20 scale","20000 20000 scale")));
    }
    @Test void quadrilinearInterpolation(){
        byte[] rgb=new byte[48];
        for(int i=0;i<16;i++){
            rgb[3*i]=(byte)((i>>3)*255);
            rgb[3*i+1]=(byte)(((i>>2)&1)*255);
            rgb[3*i+2]=(byte)((i&3)==3?255:0);
        }
        var table=new SampledCmykTransform(2,rgb);
        rgb[47]=0;
        var color=table.toRgb(.125,.375,.5,.75);
        assertEquals(.125,color.red(),1e-10);
        assertEquals(.375,color.green(),1e-10);
        assertEquals(.375,color.blue(),1e-10);
        assertEquals(1,table.toRgb(0,0,1,1).blue());
        assertThrows(IllegalArgumentException.class,()->new SampledCmykTransform(22,rgb));
        assertThrows(IllegalArgumentException.class,()->new SampledCmykTransform(3,rgb));
        assertThrows(IllegalArgumentException.class,()->table.toRgb(Double.NaN,0,0,0));
    }
}
