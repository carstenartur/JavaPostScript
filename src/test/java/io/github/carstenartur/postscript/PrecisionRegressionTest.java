package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrecisionRegressionTest {
    @Test void managedInkKeepsFractionalDecode(){
        var vm=new Interpreter(100000,new PortableTrueType(),10000,10000,10000,null,
                (c,m,y,k)->new GraphicsModel.Color(c*255,0,0));
        for(int bits:new int[]{1,2,4,8,12,16}){
            for(String input:List.of("<ffffffffffffffff>","[<ffff> <ffff> <ffff> <ffff>]")){
                String ps="/DeviceCMYK setcolorspace << /ImageType 1 /Width 1 /Height 1 /BitsPerComponent "+bits+
                    " /ImageMatrix [1 0 0 -1 0 1] /Decode [0 0.001 0 1 0 1 0 1] /MultipleDataSources "+
                    input.startsWith("[")+" /DataSource "+input+" >> image";
                assertEquals(65,vm.render(ps).drawings().getFirst().raster().sample(0,0,0),ps);
            }
        }
    }

    @Test void encryptedFontIntervalStopsAtItsOwnBoundary(){
        var vm=new Interpreter(100000);
        String payload="d9d66f632a4812fbae89f8a58f6531e5c87ba80e5ac7f297101b41ac04d77f83c3f9765d1fd90889308603303f98000e9cbcd198912be9";
        String ps="<ff"+payload+"00> 1 "+payload.length()/2+" getinterval eexec x countdictstack";
        assertEquals(List.of(42d,3d),vm.execute(ps));
        assertEquals(List.of(42d,3d),vm.executeStreaming(ps));
        var input=new PsString(3);
        input.set(1,255);
        var reader=input.view(1,1).reader();
        assertEquals(255,reader.getAsInt());
        assertEquals(-1,reader.getAsInt());
    }

    @Test void firstExecutionSeesWritesAndRestore(){
        var vm=new Interpreter(100000);
        String program="/p {1} def save /p load 0 9 put p exch restore p";
        assertEquals(List.of(9d,1d),vm.execute(program));
        assertEquals(List.of(9d,1d),vm.executeStreaming(program));
    }
}
