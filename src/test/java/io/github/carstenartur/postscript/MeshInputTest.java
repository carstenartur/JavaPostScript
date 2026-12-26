package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MeshInputTest {
    private static final String TRIANGLE="0000000000FF00400000FFFF";
    private static final String PATCH="000000005500AA00FF55FFAAFFFFFFFFAAFF55FF00AA0055000040FFBF";
    private final Interpreter vm=new Interpreter(100000);

    private static String program(int type,int coordinate,int component,int flag,String data){
        return "<< /ShadingType "+type+" /ColorSpace /DeviceGray /BitsPerCoordinate "+coordinate+
                " /BitsPerComponent "+component+" /BitsPerFlag "+flag+
                " /VerticesPerRow 2 /Decode [0 40 0 40 0 1] /DataSource "+data+" >> shfill";
    }

    private static String input(int type,String data){
        return program(type,8,8,8,data);
    }

    private void rejects(String expected,String program){
        var failure=assertThrows(IllegalArgumentException.class,()->vm.render(program));
        assertTrue(failure.getMessage().contains(expected),failure::getMessage);
    }

    @Test void streamsAndStringsProduceTheSameGeometry(){
        for(int type:new int[]{4,6}){
            String hex=type==4?TRIANGLE:PATCH;
            var direct=vm.render(input(type,"<"+hex+">")).drawings().getFirst().shading();
            var streamed=vm.render(input(type,"("+hex+">) /ASCIIHexDecode filter")).drawings().getFirst().shading();
            assertEquals(direct,streamed);
            if(type==4){
                var triangle=assertInstanceOf(MeshShading.class,direct).triangles().getFirst();
                assertEquals(40,triangle.b().x());
                assertEquals(List.of(1d),triangle.c().values());
            }else{
                var patch=assertInstanceOf(PatchShading.class,direct).patches().getFirst();
                assertEquals(12,patch.points().size());
                assertEquals(4,patch.colors().size());
            }
        }
    }

    @Test void payloadLimitsApplyToBothKindsOfSource(){
        var limited=new Interpreter(10000,(name,text)->null,10000,8,100);
        for(int type:new int[]{4,6}){
            for(String data:List.of("<"+TRIANGLE+">","("+TRIANGLE+">) /ASCIIHexDecode filter")){
                var failure=assertThrows(IllegalArgumentException.class,()->limited.render(input(type,data)));
                assertTrue(failure.getMessage().contains(type==4?"limitcheck: mesh data":"limitcheck: patch data"),
                        failure::getMessage);
            }
        }
    }

    @Test void invalidPrecisionsFailBeforeReadingData(){
        for(int type:new int[]{4,6,7}){
            String expected=type==4?"mesh precision":"patch precision";
            rejects(expected,program(type,3,8,8,"false"));
            rejects(expected,program(type,8,24,8,"false"));
            rejects(expected,program(type,8,8,1,"false"));
        }
        rejects("mesh data source",input(4,"false"));
        rejects("patch source",input(6,"false"));
    }

    @Test void supportedWidthsAcceptEmptyFreeFormMesh(){
        for(int coordinate:new int[]{1,2,4,8,12,16,24,32}){
            for(int component:new int[]{1,2,4,8,12,16}){
                for(int flag:new int[]{2,4,8})
                    assertTrue(vm.render(program(4,coordinate,component,flag,"<>")).drawings().isEmpty());
            }
        }
    }

    @Test void malformedRecordsPreserveTheirErrorCategories(){
        rejects("mesh vertices",input(4,"[0 0]"));
        rejects("mesh data length",input(4,"<0000>"));
        rejects("incomplete mesh triangle",input(4,"<00000000>"));
        rejects("mesh flag",input(4,"<01000000>"));
        rejects("mesh rows",input(5,"[0 0 0 1 1 1]"));
        rejects("patch flag",input(6,"<01>"));
        rejects("incomplete patch",input(7,"<000000>"));
        rejects("incomplete patch",input(6,"[0 0 0]"));
    }

    @Test void latticeDoesNotUseFlagBits(){
        String lattice=program(5,8,8,1,"<000000FF004000FF80FFFFFF>");
        var mesh=assertInstanceOf(MeshShading.class,vm.render(lattice).drawings().getFirst().shading());
        assertEquals(2,mesh.triangles().size());
        var raster=mesh.raster(0,0,40,40,4,4,16);
        assertEquals(255,raster.sample(1,1,3));
        assertTrue(raster.sample(0,3,0)<raster.sample(3,0,0));
        assertThrows(IllegalArgumentException.class,()->mesh.raster(0,0,40,40,4,4,15));
    }

    @Test void continuationFlagsReuseTheCorrectVertices(){
        String data="[0 0 0 0 0 1 0 1 0 0 1 0 1 1 1 1 2 2 2 0]";
        var mesh=assertInstanceOf(MeshShading.class,vm.render(input(4,data)).drawings().getFirst().shading());
        var first=mesh.triangles().get(0);
        var second=mesh.triangles().get(1);
        var third=mesh.triangles().get(2);
        assertSame(first.b(),second.a());
        assertSame(first.c(),second.b());
        assertSame(second.a(),third.a());
        assertSame(second.c(),third.b());
    }
}
