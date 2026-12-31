package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Original probes for PLRM §§4.3.3 and 8.2 at host-specific limits. */
class TransformationSemanticsTest {
    private static void both(Interpreter vm,String program,Object... result){
        assertEquals(List.of(result),vm.executeObjects(program),program);
        assertEquals(List.of(result),vm.executeStreaming(program),program);
    }

    @Test void deviceAndCurrentTransformsAreIndependent(){
        var device=new Interpreter.RasterDevice(10,20,2,100,80);
        var raster=new Interpreter(100000,new PortableTrueType(),1000000,1000000,1000000,
                null,null,null,null,Interpreter.MaskSampling.HONOR_HINT,device);
        for(int level=1;level<=3;level++){
            both(raster.withLanguageLevel(LanguageLevel.of(level)),"""
                    [2 1 -1 3 4 5] setmatrix 3 2 transform
                    3 2 matrix currentmatrix transform 8 14 itransform
                    10 20 matrix defaultmatrix transform initmatrix 1 1 dtransform
                    """,8d,14d,8d,14d,3d,2d,20d,40d,2d,-2d);
        }
    }

    @Test void failedProductsLeaveTargetAndCurrentMatrixIntact(){
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.of(level));
            both(vm,"""
                    /dst [6 5 4 3 2 1] def
                    { [2 0 0 1 0 1e308] [2 0 0 2 0 0] dst concatmatrix } stopped
                    { clear $error /errorname get /undefinedresult eq } { clear false } ifelse
                    dst aload pop
                    """,true,6d,5d,4d,3d,2d,1d);
            both(vm,"""
                    [2 0 0 1 9 10] setmatrix { 1e308 1 scale } stopped
                    { clear $error /errorname get /undefinedresult eq } { clear false } ifelse
                    1 2 transform
                    """,true,11d,12d);
        }
    }

    @Test void writesInvalidateCachedInstructionsAndParticipateInRestore(){
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.of(level));
            both(vm,"""
                    /m {7 8 9 10 11 12} def m clear
                    save /m load identmatrix pop m 7 -1 roll restore m
                    """,1d,0d,0d,1d,0d,0d,7d,8d,9d,10d,11d,12d);
        }
    }

    @Test void matrixCreationChecksTheOperandLimit(){
        for(int level=2;level<=3;level++){
            both(new Interpreter(100000).withLanguageLevel(LanguageLevel.of(level)),"""
                    << /MaxOpStack 8 >> setuserparams
                    { 1 2 3 4 5 6 7 8 matrix } stopped
                    { length 8 eq $error /errorname get /stackoverflow eq and } { false } ifelse
                    """,true);
        }
    }
}
