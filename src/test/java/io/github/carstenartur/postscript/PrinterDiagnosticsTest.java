// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrinterDiagnosticsTest {
    private static final String DEVICE="(%JavaPostScript%) currentdevparams ";
    private static Interpreter host(){
        return new Interpreter(100000).withPrinter(new VirtualPrinter("Hannover",128,60,
                Instant.parse("2026-12-31T23:15:09Z").toEpochMilli(),VirtualPrinter.Runtime.JVM));
    }

    @Test void allReportsFitThePlaygroundBudget() throws Exception {
        for(var level:LanguageLevel.values()){
            for(String name:List.of("printer-clock","printer-configuration","interpreter-diagnostics")){
                String source=Files.readString(Path.of("examples/debugger/"+name+".ps"));
                var frame=host().withLanguageLevel(level).debug(source,100000,-1);
                assertNull(frame.failure(),level+" "+name);
                assertEquals("",frame.next());
                assertEquals(0,frame.operands());
                assertTrue(frame.page().drawings().size()>30);
                assertTrue(frame.bindings().contains("psLevel = "+level.number()));
                if(name.equals("printer-clock")&&level.number()>1){
                    assertTrue(frame.bindings().containsAll(List.of("day = 1","month = 1","year = 2027",
                            "hour = 0","minute = 15","second = 9","offsetMinutes = 60")));
                }
            }
        }
    }

    @Test void calendarUsesLocalWeekdayWithSundayZero(){
        String program="(%Calendar%) currentdevparams begin Weekday Running Type /Special eq end";
        assertEquals(List.of(5d,true,true),host().executeObjects(program));
        var sunday=new VirtualPrinter("West",0,-60,Instant.parse("2027-01-04T00:15:00Z").toEpochMilli(),
                VirtualPrinter.Runtime.JVM);
        assertEquals(List.of(0d,true,true),host().withPrinter(sunday).executeStreaming(program));
    }

    @Test void printerIdentityAndCapabilities(){
        var vm=host();
        String query="/d "+DEVICE+"def ";
        assertEquals(List.of(true,true,true,true,true,true,true),vm.executeObjects(query+
                "serialnumber 128 eq currentsystemparams /PrinterName get (Hannover) eq "+
                "d /Runtime get (JVM) eq d /BuildVersion get productversion eq "+
                "d /GitCommit get ("+BuildIdentity.COMMIT+") eq "+
                "d /MaxSteps get 100000 eq d /OutputCapabilities get /HWResolution known"));
        assertEquals(List.of(true),vm.executeObjects("/Fixed findfont pop "+DEVICE+
                "/FontSubstitutions get (Fixed -> Courier) eq"));
        assertEquals(List.of(true),vm.executeObjects(DEVICE+"/FontSubstitutions get () eq"));
        assertThrows(IllegalArgumentException.class,()->vm.executeObjects("(%JavaPostScript%) << /MaxSteps 1 >> setdevparams"));
        assertThrows(IllegalArgumentException.class,()->vm.executeObjects("<< /PageCount 0 >> setsystemparams"));
        assertThrows(IllegalArgumentException.class,()->new VirtualPrinter("x",0,1081,null,VirtualPrinter.Runtime.JVM));
    }

    @Test void replayDoesNotAdvanceThePrinter(){
        var vm=host();
        try(var session=vm.portableDebugger("<< /NumCopies 2 >> setpagedevice showpage "+DEVICE+"/JobPages get")){
            var end=DebugSession.Request.at(100000);
            assertEquals(List.of("2"),session.seek(end).frame().stack());
            session.seek(DebugSession.Request.at(0));
            assertEquals(List.of("2"),session.seek(end).frame().stack());
        }
        assertEquals(List.of(2d,2d),vm.withLanguageLevel(LanguageLevel.LEVEL_3)
                .execute(DEVICE+"/JobCount get currentsystemparams /PageCount get"));
    }
}
