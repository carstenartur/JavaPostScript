// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import static io.github.carstenartur.postscript.DebugSession.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class PrinterClockTest {
    private final Interpreter vm=new Interpreter(100000);

    @Test void deviceIsAReadOnlyClockWithFreshDictionaries(){
        var frame=vm.debug("(%Calendar%) currentdevparams /Year 0 put "+
                "(%Calendar%) currentdevparams /Year get 2000 gt",1000,-1);
        assertNull(frame.failure());
        assertEquals(java.util.List.of("true"),frame.stack());
        assertTrue(vm.debug("(%Calendar%) << /Year 1980 >> setdevparams",1000,-1)
                .failure().contains("invalidaccess"));
    }

    @Test void exampleStopsOnAssignmentAndReplays() throws Exception {
        var source=Files.readString(Path.of("examples/debugger/printer-clock.ps"));
        for(boolean portable:new boolean[]{false,true}){
            try(var session=portable?vm.portableDebugger(source):vm.debugger(source)){
                var write=session.seek(new Request(100000,0,Set.of(),false,null,new Watch(Access.WRITE,"second"),-1));
                assertNull(write.frame().failure());
                assertEquals("write second",write.trace().reason());
                var values=write.frame().bindings();
                for(String key:"printer psVersion psRevision year month day hour minute second".split(" "))
                    assertTrue(values.stream().anyMatch(v->v.startsWith(key+" = ")),values.toString());
                var end=session.seek(Request.at(100000)).frame();
                assertNull(end.failure());
                assertEquals(0,end.operands());
                assertEquals(values,session.seek(Request.at(write.frame().step())).frame().bindings());
            }
        }
    }
}
