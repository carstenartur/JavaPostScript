package io.github.carstenartur.postscript;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FileOperatorBoundaryTest {
    @Test void unmountedRamHidesBothFormsOfName(){
        for(String name: Set.of("page","%ram%page")){
            var files=new VirtualFileSystem(Map.of(name,new byte[]{1}),Set.of(),100);
            var vm=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,null,files)
                    .withLanguageLevel(LanguageLevel.LEVEL_3);
            String hide="(%ram%) << /Mounted false >> setdevparams ("+name+") ";
            assertEquals(java.util.List.of(false),vm.executeObjects(hide+"status"));
            assertThrows(IllegalArgumentException.class,()->vm.executeObjects(hide+"(r) file"));
        }
    }

    @Test void scratchIsPrivateAndBounded(){
        var files=VirtualFileSystem.scratch(4);
        var vm=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,null,files);
        vm.executeObjects("(%ram%0) (w) file dup -1 write dup 256 write closefile");
        assertArrayEquals(new byte[]{-1,0},files.output("%ram%0"));
        assertNull(VirtualFileSystem.scratch(4).output("%ram%0"));
        assertThrows(IllegalArgumentException.class,()->vm.executeObjects("(%ram%2) (w) file"));
        assertThrows(IllegalArgumentException.class,()->vm.executeObjects("(%ram%1) (w) file (12345) writestring"));
    }
}
