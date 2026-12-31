package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic page sequences based on PLRM 3rd ed. §§6.2.6, 8.2. */
class PageDeviceProcedureTest {
    private final Interpreter vm=new Interpreter(200_000).withLanguageLevel(LanguageLevel.LEVEL_3);
    private void both(String program,Object... result){
        assertEquals(List.of(result),vm.executeObjects(program),program);
        assertEquals(List.of(result),vm.executeStreaming(program),program);
    }
    private void pages(String program,Integer... sizes){
        var streamed=new ArrayList<GraphicsModel.Page>();
        vm.renderPagesStreaming(program,streamed::add);
        var pages=vm.renderPages(program);
        assertEquals(List.of(sizes),pages.stream().map(p->p.drawings().size()).toList(),program);
        assertEquals(pages,streamed,program);
        assertEquals(pages,vm.renderPagesStreaming(program),program);
    }

    @Test void defaultsAreExecutableAndQueryIsReadOnly(){
        both("{ currentpagedevice /NumCopies 23 put } stopped { clear $error /errorname get /invalidaccess eq } if",true);
        both("""
            currentpagedevice /p exch def p wcheck
            p /Install get exec 5 p /BeginPage get exec
            12 0 p /EndPage get exec 12 1 p /EndPage get exec 12 2 p /EndPage get exec
            """,false,true,true,false);
        both("""
            /b { pop } def << /BeginPage /b load >> setpagedevice true setglobal
            currentpagedevice dup gcheck exch /BeginPage get /b load eq currentglobal
            """,false,true,true);
    }
    @Test void installPrecedesTheResetAndSetsANewDefaultMatrix(){
        both("""
            /calls 0 def 7 11 translate 5 setlinewidth
            << /PageOffset [2 3] /Install { /calls calls 1 add def 3 4 translate 9 setlinewidth }
               /BeginPage { /n exch def currentlinewidth } /EndPage {pop pop false} >> setpagedevice
            calls n 0 0 transform
            6 8 translate initmatrix 0 0 transform
            showpage calls n
            << /NumCopies 2 >> setpagedevice calls n 0 0 transform
            """,1d,1d,0d,5d,1d,5d,1d,1d,1d,1d,1d,2d,0d,5d,1d);
        both("""
            8 setlinewidth 3 4 translate .25 setgray { 1 exch sub } settransfer
            << >> setpagedevice currentlinewidth currentgray 0 0 transform .25 currenttransfer exec
            """,1d,0d,0d,0d,.25d);
    }
    @Test void deviceDependentSettingsAndClipStackSurviveInitGraphics(){
        both("""
            << /Install { 7 setflat .125 setsmoothness false setstrokeadjust } >> setpagedevice
            2 3 4 5 rectclip clipsave initgraphics cliprestore clippath pathbbox
            showpage currentflat currentsmoothness currentstrokeadjust
            """,2d,3d,6d,8d,7d,.125d,false);
    }
    @Test void pendingHooksCannotLeakFreshObjectsThroughVmRestore(){
        both("""
            /s save def << /EndPage { pop pop 1 array false } >> setpagedevice
            { s restore } stopped { clear $error /errorname get /invalidrestore eq } if
            """,true);
    }
    @Test void endPageCanCombineTwoLogicalPagesAndDecorateBoth(){
        String program="""
            << /BeginPage { pop 1 1 2 2 rectfill }
               /EndPage { pop 9 9 1 1 rectfill 2 mod 1 eq } >> setpagedevice
            3 3 1 1 rectfill showpage 5 5 1 1 rectfill showpage
            """;
        pages(program,6);
        pages(program+" << /NumCopies 2 >> setpagedevice",6);
        pages(program+" gsave << /NumCopies 2 >> setpagedevice grestore",6);
        assertEquals(6,vm.render(program).drawings().size());
        pages(program+"6 6 1 1 rectfill showpage",6);
        pages(program+"6 6 1 1 rectfill showpage showpage",6,5);
    }
    @Test void suppressedOutputDoesNotProduceAnImplicitPage(){
        String p="<< /EndPage { pop pop false } >> setpagedevice 2 3 4 5 rectfill showpage ";
        pages(p);
        assertTrue(vm.render(p).drawings().isEmpty());
        pages(p+"<< /EndPage { pop pop true } >> setpagedevice showpage",0);
        pages("<< /NumCopies 2 /EndPage { 2 eq exch pop } >> setpagedevice 3 3 2 2 rectfill << >> setpagedevice",1,1);
    }
    @Test void copiesDoNotMultiplyCallbacksAndCopyPagePreservesTheGraphicsState(){
        String program="""
            << /NumCopies 2 /BeginPage { /b exch def } /EndPage { /r exch def /a exch def true } >> setpagedevice
            5 setlinewidth 1 2 3 4 rectfill copypage a r b currentlinewidth showpage a r b currentlinewidth
            """;
        both(program,0d,0d,1d,5d,1d,0d,2d,1d);
        pages(program,1,1,0,0);
        var ll2=vm.withLanguageLevel(LanguageLevel.LEVEL_2);
        assertEquals(List.of(0d,1d,0d,5d,0d,0d,1d,1d),ll2.executeObjects(program));
        assertEquals(List.of(1,1,1,1),ll2.renderPages(program).stream().map(p->p.drawings().size()).toList());
    }
    @Test void deviceSwitchesBracketGraphicsAndVmRestoration(){
        String a="""
            << /PageDeviceName /First /BeginPage { currentpagedevice /PageDeviceName get /First eq }
               /EndPage { false } >> setpagedevice showpage
            """;
        String b="""
            << /PageDeviceName /Other /BeginPage { pop } /EndPage { currentpagedevice /PageDeviceName get /Other eq false } >> setpagedevice
            """;
        // An EndPage procedure may leave diagnostic values below its boolean.
        for(String transition:List.of("gsave "+b+" grestore","gsave gsave "+b+" grestoreall",
                "/g gstate def "+b+" g setgstate","save /s exch def "+b+" s restore")){
            both(a+transition,0d,true,0d,0d,1d,true,1d,2d,0d,2d,true,0d,true);
        }
        both(a+"gsave grestore gstate setgstate save restore showpage",
                0d,true,0d,0d,1d,true,1d,0d,2d,true);
    }
    @Test void nullDeviceDoesNotRunCallbacksOrDestroyTheSuspendedPage(){
        String program="""
            << /BeginPage { /n exch def } /EndPage { /reason exch def pop true } >> setpagedevice
            1 1 1 1 rectfill gsave nulldevice currentpagedevice length erasepage showpage
            grestore n showpage n reason
            """;
        both(program,0d,0d,1d,0d);
        pages(program,1);
    }
    @Test void invalidRequestsDoNotDeactivateTheCurrentDevice(){
        String setup="/calls 0 def << /EndPage { pop pop /calls calls 1 add def false } >> setpagedevice ";
        for(String invalid:List.of("/Install 4","/BeginPage (invalid)","/EndPage true","/EndPage {} noaccess",
                "/PageOffset [4]","/HWResolution [1 -3]","/NumCopies 101","/Policies 1","/HostCommand (denied)")){
            both(setup+"{ << "+invalid+" >> setpagedevice } stopped { clear calls } { -1 } ifelse",0d);
        }
    }
    @Test void changesToPoliciesApplyImmediatelyAndReportOnlyIgnoredKeys(){
        both("""
            /reported 0 def /begun 0 def
            /prefs << /Sorter 1 /PolicyReport {
                /reported reported 1 add def /seen begun def
                dup /Sorter get exch /Staple get
                << /NumCopies 3 >> setpagedevice
            } >> def
            << /BeginPage { pop /begun begun 1 add def } /Policies prefs >> setpagedevice
            prefs /Sorter 0 put
            << /Staple true /Sorter 3 /Policies << /Staple 1 >> >> setpagedevice
            reported seen begun currentpagedevice dup /NumCopies get exch dup /Sorter known exch /Staple known
            currentpagedevice /Policies get dup /Sorter get exch /Staple get
            """,1d,1d,1d,2d,3d,3d,false,false,1d,1d);
    }
    @Test void policyFailureIsAtomicAndDoesNotBypassHostLimits(){
        both("""
            << /NumCopies 2 /Policies << /PolicyNotFound 1 /Tray 0 >> >> setpagedevice
            { << /NumCopies 3 /Tray 7 /Policies << /NewKey 1 >> >> setpagedevice } stopped
            { clear $error /errorname get /configurationerror eq } if
            currentpagedevice dup /NumCopies get exch /Policies get /NewKey known
            """,true,2d,false);
        both("""
            << /Policies << /PolicyNotFound 1 >> /Unknown 9 >> setpagedevice
            gsave << /Policies << /Unknown 2 >> >> setpagedevice
            { << /Unknown 4 >> setpagedevice } stopped { clear $error /errorname get /configurationerror eq } if
            grestore << /Unknown 4 >> setpagedevice currentpagedevice /Unknown known
            """,true,false);
        for(String invalid:List.of("/NumCopies 101","/HWResolution [2 -1]","/PageSize [40000 90]",
                "/Policies << /PolicyNotFound 3 >>","/Policies << /PageSize 8 >>")){
            both("<< /Policies << /PolicyNotFound 1 >> >> setpagedevice { << "+invalid+
                    " >> setpagedevice } stopped { clear $error /errorname get /rangecheck eq } if",true);
        }
    }
    @Test void nestedPageOperationsAreUndefinedAndAnErrorDoesNotLatchTheGuard(){
        for(String nested:List.of("copypage","showpage","<< >> setpagedevice")){
            both("<< /EndPage { pop pop { "+nested+" } stopped { clear $error /errorname get /undefined eq } if false } >> setpagedevice showpage",true);
        }
        both("""
            /bad true def << /EndPage { pop pop bad { 88 } { false } ifelse } >> setpagedevice
            { showpage } stopped { clear $error /errorname get /typecheck eq } if /bad false def showpage
            """,true);
        both("""
            << /EndPage { pop pop } >> setpagedevice
            { showpage } stopped { clear $error /errorname get /stackunderflow eq } if
            """,true);
    }
}
