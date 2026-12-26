package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParameterAndIndexTest {
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType());
    @Test void nestedUserParameters(){
        String read=" currentuserparams dup /VMThreshold get exch dup /VMReclaim get exch /JobName get ";
        assertEquals(List.of(20000d,-1d,"outer",8000000d,0d,""),vm.executeObjects(
                "save << /JobName (outer) /VMThreshold 20000 >> setuserparams -1 vmreclaim "+
                "save 54321 setvmthreshold -2 vmreclaim restore "+read+"4 -1 roll restore "+read));
        assertEquals(List.of(100000d,128d,128d),vm.execute(
                "save << /MaxOpStack 500 /MaxDictStack 20 /MaxExecStack 30 >> setuserparams restore "+
                "currentuserparams dup /MaxOpStack get exch dup /MaxDictStack get exch /MaxExecStack get"));
        assertEquals(List.of(10000d),vm.execute("save 42 setcachelimit restore currentcacheparams 4 1 roll cleartomark"));
    }
    @Test void partialHexByte(){
        for(String pre:List.of("","save ")){
            var values=vm.executeStreaming(pre+"currentfile 2 string readhexstring ABC");
            assertEquals(List.of("\253",false),values.subList(values.size()-2,values.size()));
        }
        assertEquals(List.of("\253",false),vm.executeObjects("(ABC) /ReusableStreamDecode filter 2 string readhexstring"));
        assertEquals(List.of(5d,3d,0d),vm.execute("/ABCDE length /abc cvx length / length"));
    }
    @Test void indexedCidRanges(){
        var ranges=new ArrayList<CMapIndex.Range>();
        for(int i=2047;i>=0;i--)ranges.add(new CMapIndex.Range(2,i*2,i*2,i,0,false));
        ranges.add(new CMapIndex.Range(2,0,65535,17,1,true));
        var spaces=List.of(new CMapIndex.Range(2,0,65535,-1,0,false));
        var index=new CMapIndex(spaces,ranges,()->{});
        int[] steps={0};
        assertEquals(new CMapIndex.Code(2047,0,2),index.decode("\017\376",0,()->steps[0]++));
        assertTrue(steps[0]<=14);
        assertEquals(new CMapIndex.Code(17,1,2),index.decode("\017\377",0,()->{}));
        ranges.add(new CMapIndex.Range(2,4094,4095,3,2,false));
        var child=new CMapIndex(spaces,ranges,()->{});
        assertEquals(new CMapIndex.Code(3,2,2),child.decode("\017\376",0,()->{}));
        assertEquals(new CMapIndex.Code(2047,0,2),index.decode("\017\376",0,()->{}));
    }
    @Test void nearestMaskPreservesColorHint(){
        var nearest=new Interpreter(100000,new PortableTrueType(),100000,100000,100000,null,null,null,null,Interpreter.MaskSampling.NEAREST);
        String ps=AlignedImageTest.PS.replace("/ImageType 1","/ImageType 1 /Interpolate true");
        var image=nearest.render(ps).drawings().getFirst().raster();
        assertEquals(255,image.sample(9,0,3));
        assertEquals(0,image.sample(10,0,3));
        assertEquals(29,image.sample(9,0,0));
    }
}
