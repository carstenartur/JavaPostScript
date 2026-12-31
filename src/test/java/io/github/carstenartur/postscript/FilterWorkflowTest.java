package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** PLRM 3rd ed., §§3.7.3, 3.13.1 and 3.13.2, and the rcheck/wcheck operators. */
class FilterWorkflowTest {
    private final Interpreter vm=new Interpreter(100000);

    private void both(String program,Object... result){
        assertEquals(List.of(result),vm.executeObjects(program));
        assertEquals(List.of(result),vm.executeStreaming(program));
    }
    private void fails(String program,String error){
        var failure=assertThrows(IllegalArgumentException.class,()->vm.executeObjects(program));
        assertTrue(failure.getMessage().startsWith(error),failure::getMessage);
    }
    @Test void splitHexInputStopsAtFirstMarker(){
        both("""
            /parts [(4) (14) (2>FF) (43)] def /pos 0 def
            /f { parts pos get /pos pos 1 add def } /ASCIIHexDecode filter def
            pos f 9 string readstring pos f status
            """,0d,"AB",false,3d,false);
    }
    @Test void emptySourceReturnsEofOnceAndSupportsExecuteOnly(){
        both("""
            /i 0 def /f { /i i 1 add def i 1 eq { (xyz) } { () } ifelse }
              executeonly 0 () /SubFileDecode filter def
            f 9 string readstring f read i
            ""","xyz",false,false,2d);
    }
    @Test void procedureMayNotRecursivelyReadItsFilterOrReturnInvalidData(){
        fails("/f {f read} /ASCIIHexDecode filter def f read","invalidaccess");
        fails("/f {f closefile (41>)} /ASCIIHexDecode filter def f read","invalidaccess");
        fails("{5} /ASCIIHexDecode filter read","typecheck");
        fails("{(ABC) noaccess} /ASCIIHexDecode filter read","invalidaccess");
        fails("{(ABC)} noaccess /ASCIIHexDecode filter","invalidaccess");
    }
    @Test void accessDependsOnFileDirection(){
        both("""
            /src (AB>) /ASCIIHexDecode filter def /dest 3 string /NullEncode filter def
            src rcheck src wcheck dest rcheck dest wcheck
            src closefile dest closefile src rcheck dest wcheck
            """,true,false,false,true,true,true);
    }
    // PLRM §8.2, filter (p. 590). Only retained composite operands determine VM.
    @Test void retainedSourceAndTargetOverrideTheCurrentAllocationMode(){
        both("""
            /local (41>) def true setglobal /shared (41>) def
            local /NullEncode filter gcheck local /ASCIIHexDecode filter gcheck
            local /ReusableStreamDecode filter gcheck
            false setglobal
            shared << >> /NullEncode filter /ASCIIHexEncode filter gcheck
            shared << >> /ASCIIHexDecode filter cvx gcheck
            shared /ReusableStreamDecode filter gcheck
            """,false,false,false,true,true,true);
        both("""
            /local {()} def true setglobal /shared {()} def
            /local load /ASCIIHexDecode filter gcheck false setglobal
            /shared load /NullEncode filter gcheck
            """,false,true);
    }
    @Test void retainedMarkerAndDctDictionaryConstrainAllocation(){
        both("""
            true setglobal /g (41>) def /marker (>) def false setglobal
            g 0 (>) /SubFileDecode filter gcheck
            g 0 marker /SubFileDecode filter gcheck
            g << /EODString (>) >> /SubFileDecode filter gcheck
            g << /EODString marker >> /SubFileDecode filter gcheck
            """,false,true,false,true);
        both("""
            true setglobal /g 1024 string def /p << /Columns 1 /Rows 1 /Colors 1 >> def false setglobal
            g << /Columns 1 /Rows 1 /Colors 1 >> /DCTEncode filter dup gcheck exch dup 42 write closefile
            g p /DCTEncode filter dup gcheck exch dup 42 write closefile
            """,false,true);
        var jpeg=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,new PortableJpegDecoder());
        String ps="""
            true setglobal /g () def /params << >> def false setglobal
            g << >> /DCTDecode filter gcheck g params /DCTDecode filter gcheck
            g /DCTDecode filter gcheck
            """;
        assertEquals(List.of(false,true,true),jpeg.executeObjects(ps));
        assertEquals(List.of(false,true,true),jpeg.executeStreaming(ps));
    }
    @Test void globalFiltersSurviveRestoreAndLocalFiltersCannotEscape(){
        both("""
            true setglobal /g (41>) def /out 3 string def false setglobal
            save globaldict /r g /ASCIIHexDecode filter put
            globaldict /w out /ASCIIHexEncode filter put restore
            globaldict /r get read globaldict /w get dup 65 write closefile out
            """,65d,true,"41>");
        for(String make:List.of("local /NullEncode filter","local /ASCIIHexDecode filter",
                "local /ASCIIHexDecode filter cvx","local /ReusableStreamDecode filter")){
            both("/local (41>) def true setglobal {globaldict /f "+make+
                    " put} stopped {clear $error /errorname get /invalidaccess eq} if",true);
            both("/local (41>) def save true setglobal "+make+
                    " exch {restore} stopped {clear $error /errorname get /invalidrestore eq} if",true);
        }
    }
    @Test void restoringAcrossActiveFilterFailsBeforeChangingTheVm(){
        // The procedures predate the checkpoint. Only the active filter is new.
        String verify="""
             /action load stopped {clear $error /errorname get /invalidrestore eq marker} if
             s restore /marker where {pop true} {false} ifelse
             """;
        both("""
            /cb {s restore (41>)} def /action {f read} def
            /s save def /marker 23 def /f /cb load /ASCIIHexDecode filter def
            """+verify,true,23d,false);
        both("""
            /cb {pop pop s restore 4 string} def /action {f 65 write} def
            /s save def /marker 23 def /f /cb load /NullEncode filter def
            """+verify,true,23d,false);
    }
    @Test void callbacksCanRestoreTheirOwnNestedSaves(){
        both("""
            /f {save /temporary 8 def restore (41>)} /ASCIIHexDecode filter def
            f read f status /temporary where {pop true} {false} ifelse
            """,65d,true,false,false);
        both("""
            /s 2 string def /f {pop pop save /temporary 7 def restore s} /NullEncode filter def
            f (AB) writestring f closefile s /temporary where {pop true} {false} ifelse
            ""","AB",false);
    }
    @Test void restoreValidatesFiltersAndDoesNotInvokeTargetCallbacks(){
        fails("save 2 string /NullEncode filter exch restore","invalidrestore");
        fails("save (00>) /ASCIIHexDecode filter cvx exch restore","invalidrestore");
        both("""
            /s 3 string def save /f s /ASCIIHexEncode filter def f 65 write
            {pop pop 123 10 string} /NullEncode filter pop restore s
            ""","41>");
    }
}
