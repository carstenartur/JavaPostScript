package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SharedProcedureTest {
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType());

    @Test void mutationAndRollback(){
        assertEquals(List.of(3d,7d,3d),vm.execute("/a [1 2 /add cvx] def /p a cvx def p save a 0 5 put p exch restore p"));
        assertEquals(List.of(8d,4d),vm.execute("/p {1 4} def /p load cvlit 0 8 put p"));
        assertEquals(List.of(2d,8d),vm.execute("/p {1 2 3} def /q /p load 1 2 getinterval def /q load 1 8 put q"));
        assertEquals(List.of(4d,5d),vm.execute("/p {1 2} def 4 5 /p load astore pop p"));
        assertEquals(List.of(3d),vm.execute("0 {1 2} {add} forall"));
        assertThrows(IllegalArgumentException.class,()->vm.execute("[1] readonly cvx 0 2 put"));
        assertThrows(IllegalArgumentException.class,()->vm.execute("{1} readonly cvlit 0 2 put"));
    }
    @Test void sharedBinaryBodies(){
        for(int mode=1;mode<=4;mode++){
            var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),10000);
            var job=new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,null,files);
            job.executeObjects(mode+" setobjectformat /a [1 2 /add cvx] def [a a cvx] 0 printobject");
            String data=new String(files.output("%stdout"),StandardCharsets.ISO_8859_1);
            assertEquals(List.of(3d,9d),vm.execute(data+" /a exch def a 1 get exec a 0 get 1 8 put a 1 get exec"));
        }
    }
    @Test void copiesRespectDevice(){
        var pages=vm.renderPages("<< /NumCopies 2 >> setpagedevice 1 1 2 2 rectfill copypage 2 2 3 3 rectfill showpage");
        assertEquals(List.of(1,1,2,2),pages.stream().map(p->p.drawings().size()).toList());
    }
}
