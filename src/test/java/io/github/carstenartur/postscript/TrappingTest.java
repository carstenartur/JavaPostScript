package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Synthetic programs for PLRM, third edition, §§6.3.2, 6.3.3 and 8.2. */
class TrappingTest {
    private static final String BEGIN="/Trapping /ProcSet findresource begin ";
    private final Interpreter vm=new Interpreter(100_000);

    private void both(String source,Object... expected) {
        assertEquals(List.of(expected),vm.executeObjects(source),source);
        assertEquals(List.of(expected),vm.executeStreaming(source),source);
    }
    private void error(String request,String name) {
        both(BEGIN+"{"+request+"} stopped {clear $error /errorname get /"+name+" eq} if end",true);
    }

    @Test void scopeAndDeviceCapabilities() {
        both("""
            systemdict /settrapparams known /settrapzone where
            /Trapping /ProcSet resourcestatus {pop pop true} {false} ifelse
            (Trapp*) {cvn /Trapping eq} 16 string /ProcSet resourceforall
            /Trapping /ProcSet findresource dup wcheck exch begin
            /settrapparams load type /operatortype eq /currenttrapparams load xcheck /settrapzone load xcheck
            end /currenttrapparams where
            1001 /TrappingType resourcestatus currentpagedevice /Trapping known
            """,false,false,true,true,false,true,true,true,false,false,false);
        both(BEGIN+"currenttrapparams pop end {currenttrapparams} stopped $error /errorname get /undefined eq",
                true,true);
    }

    @Test void cumulativeSettingsAndNullResetsAcrossGraphicsAndVmSaves() {
        both(BEGIN+"""
            << /Enabled true /TrapWidth .25 /BlackWidth .7 /ImageResolution 300 >> settrapparams
            gsave << /StepLimit .12 /IgnoredKey 99 >> settrapparams grestore
            1 dict begin /s save def << /TrapWidth .1 /Enabled null >> settrapparams
            currenttrapparams dup /Enabled get null eq exch /TrapWidth get
            s restore currenttrapparams
            dup /Enabled get exch dup /TrapWidth get exch dup /StepLimit get exch /IgnoredKey known
            end end
            """,true,.1,true,.25,.12,false);
        both(BEGIN+"currenttrapparams /Enabled get end",false);
    }

    @Test void copiesNestedDictionariesButSharesNameStrings() {
        both(BEGIN+"""
            2 dict begin /p << /TrapSetName (blue) /ColorantZoneDetails << /Cyan << /StepLimit .2 /Extra 1 >> >> >> def
            p settrapparams
            p /ColorantZoneDetails get /Cyan get /StepLimit .6 put
            /a currenttrapparams def
            a /TrapSetName get 0 66 put
            a /ColorantZoneDetails get /Cyan get dup /Extra known exch /StepLimit .7 put
            currenttrapparams dup /TrapSetName get (Blue) eq exch /ColorantZoneDetails get /Cyan get /StepLimit get
            a settrapparams currenttrapparams /ColorantZoneDetails get /Cyan get /StepLimit get
            << /ColorantZoneDetails << /Magenta << /TrapColorScaling 0 >> >> >> settrapparams
            currenttrapparams /ColorantZoneDetails get dup /Cyan known exch /Magenta get /TrapColorScaling get
            end end
            """,false,true,.2,.7,false,0d);
    }

    @Test void parametersRemainRestorableAcrossChangesToAllocationMode() {
        both(BEGIN+"""
            << /TrapSetName (local) >> settrapparams
            true setglobal currenttrapparams gcheck currentglobal
            save << /TrapSetName /Proof /ColorantZoneDetails null >> settrapparams
            currenttrapparams dup /ColorantZoneDetails get null eq exch gcheck
            3 -1 roll restore
            currenttrapparams /TrapSetName get (local) eq currentglobal end
            """,false,true,true,true,true,true);
    }

    @Test void acceptsBoundaryValuesAndRejectsBadTypes() {
        both(BEGIN+"""
            << /BlackDensityLimit 1.5 /BlackColorLimit 1 /TrapColorScaling 0 /SlidingTrapLimit 1
               /ImageInternalTrapping false /ImageToObjectTrapping true /ImageTrapPlacement /Spread >> settrapparams
            currenttrapparams dup /ImageToObjectTrapping get exch /ImageTrapPlacement get /Spread eq end
            """,true,true);
        error("settrapparams","stackunderflow");
        error("1 settrapparams","typecheck");
        error("1 dict noaccess settrapparams","invalidaccess");
        for(String bad:List.of("/Enabled 1","/TrapSetName false","/StepLimit (abc)",
                "/ImageTrapPlacement (Center)","/ImageResolution 100.0","/ColorantZoneDetails 0",
                "/ColorantZoneDetails << /A 2 >>","/ImageInternalTrapping /false"))
            error("<< "+bad+" >> settrapparams","typecheck");
        for(String bad:List.of("/StepLimit 0","/TrapWidth -1","/BlackWidth 0","/BlackDensityLimit -1",
                "/TrapColorScaling 1.01","/BlackColorLimit -.1","/SlidingTrapLimit 2",
                "/ColorantZoneDetails << /Cyan << /StepLimit -1 >> >>","/ImageTrapPlacement /Outside"))
            error("<< "+bad+" >> settrapparams","rangecheck");
        error("<< /ColorantZoneDetails << /Cyan 1 dict noaccess >> >> settrapparams","invalidaccess");
    }

    @Test void invalidUpdateDoesNotPartiallyCommit() {
        both(BEGIN+"""
            << /Enabled true /TrapWidth .15 >> settrapparams
            {<< /Enabled false /BlackWidth -1 /TrapWidth .23 >> settrapparams} stopped {clear} if
            currenttrapparams dup /Enabled get exch /TrapWidth get end
            """,true,.15);
    }

    @Test void zoneConsumesThePathWithoutMarkingANonTrappingDevice() {
        String ps=BEGIN+"""
            << /Enabled true >> settrapparams
            7 setlinewidth 3 4 moveto 10 5 lineto 8 12 lineto settrapzone settrapzone
            """;
        both(ps+"{currentpoint} stopped $error /errorname get /nocurrentpoint eq currentlinewidth end",true,true,7d);
        assertTrue(vm.render(ps+"fill end").drawings().isEmpty());
        assertTrue(vm.renderStreaming(ps+"fill end").drawings().isEmpty());
    }
}
