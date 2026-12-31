package io.github.carstenartur.postscript;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ResourceAndErrorTest {
    private final Interpreter i=new Interpreter(10000);
    @Test void registrationLookupRemoval(){
        assertEquals(List.of(23.0,23.0,0.0,-1.0,true,false),i.executeObjects(
                "/Example 23 /ProcSet defineresource /Example /ProcSet findresource /Example /ProcSet resourcestatus /Example /ProcSet undefineresource /Example /ProcSet resourcestatus"));
    }
    @Test void resourceSaveAndGlob(){
        assertEquals(List.of(false,7.0),i.executeObjects("/s save def /temp 5 /ProcSet defineresource pop s restore /temp /ProcSet resourcestatus /base 7 /ProcSet defineresource pop /base /ProcSet findresource"));
        assertEquals(List.of(new Interpreter.Name("a1"),new Interpreter.Name("a2")),i.executeObjects(
                "/a1 1 /ProcSet defineresource pop /a2 2 /ProcSet defineresource pop /b 3 /ProcSet defineresource pop (a?) {cvn} 20 string /ProcSet resourceforall"));
    }
    @Test void stoppedAndErrorDictionary(){
        assertEquals(List.of(1.0,true,7.0,false),i.executeObjects("{1 stop 2} stopped {3 4 add} stopped"));
        assertEquals(List.of(1.0,0.0,true,new Interpreter.Name("undefinedresult"),true),i.executeObjects("{1 0 div} stopped $error /errorname get $error /newerror get"));
        assertEquals(List.of(true,new Interpreter.Name("undefined")),i.executeObjects("{missingName} stopped $error /errorname get"));
        assertThrows(IllegalArgumentException.class,()->new Interpreter(100).executeObjects("{{} loop} stopped"));
    }
    @Test void procedureExecutionSnapshots(){
        assertEquals(List.of(0.0,1.0,2.0,2.0,0.0),i.execute("countexecstack {countexecstack {countexecstack countexecstack array execstack length} exec} exec countexecstack"));
        assertEquals(List.of(1.0,0.0,true,2.0),i.executeObjects("$error /recordstacks true put {{1 0 div} exec} stopped $error /estack get length"));
        assertThrows(IllegalArgumentException.class,()->i.execute("{0 array execstack} exec"));
    }
    @Test void customHandlersAndGlobalResources(){
        assertEquals(List.of(1.0,0.0,99.0,false),i.executeObjects("errordict /undefinedresult {pop 99} put {1 0 div} stopped"));
        assertEquals(List.of(7.0),i.executeObjects("errordict /undefined {pop 7} put missingName"));
        assertEquals(List.of(42.0),i.executeObjects("/s save def true setglobal /shared 42 /ProcSet defineresource pop false setglobal s restore /shared /ProcSet findresource"));
        assertEquals(List.of(8.0,42.0),i.executeObjects("true setglobal /shared 42 /ProcSet defineresource pop false setglobal /s save def /shared 8 /ProcSet defineresource pop /shared /ProcSet findresource s restore /shared /ProcSet findresource"));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects("/local 2 array def true setglobal /shared local /ProcSet defineresource"));
    }
    @Test void vmAndPacking(){
        assertEquals(List.of(0.0,1.0,0.0),i.execute("vmstatus pop pop save vmstatus pop pop exch restore vmstatus pop pop"));
        assertEquals(List.of(false,true,1.0,2.0),i.executeObjects("currentpacking true setpacking currentpacking 1 2 2 packedarray aload pop"));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects("1 1 packedarray 0 2 put"));
        assertEquals(List.of(true,false,true),i.executeObjects("42 gcheck 2 array gcheck true setglobal 2 array gcheck"));
    }
    @Test void randomAndConversion(){
        assertEquals(List.of(17.0,17.0),i.execute("17 srand rrand rand pop 17 srand rrand"));
        assertEquals("123",i.executeObjects("123 10 string cvs").getFirst().toString());
    }
}
