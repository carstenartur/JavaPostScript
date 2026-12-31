package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArcSemanticsTest {
    private static void both(int firstLevel,String program,Object... result){
        for(int level=firstLevel;level<=3;level++){
            var vm=new Interpreter(100_000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(result),vm.executeObjects(program),program);
            assertEquals(List.of(result),vm.executeStreaming(program),program);
        }
    }

    private static final String ELEMENTS=
            " 0 { pop pop 100 add } { pop pop 10 add } { 6 { pop } repeat 1 add } { 1000 add } pathforall";

    @Test void tangentAtCurrentPointNeedsNoConnector(){
        both(1,"0 0 moveto 3 0 3 5 3 arcto 4 { pop } repeat"+ELEMENTS,101.0);
        both(2,"0 0 moveto 3 0 3 -5 3 arct"+ELEMENTS,101.0);
    }

    @Test void nearReversalRetainsItsSmallAngle(){
        both(1,"0 0 moveto 1 0 0 1e-15 1e-15 arcto currentpoint "+
                "6 { abs 2 lt 6 1 roll } repeat",true,true,true,true,true,true);
        both(1,"0 0 moveto 1 0 0 1e-15 1e-15 arcto pop pop pop -1 sub abs 1e-10 lt",true);
    }

    @Test void directedWrapKeepsReducedEndpointAndCardinalAxes(){
        both(1,"3 5 7 0 -359999999910 arc currentpoint"+ELEMENTS,3.0,12.0,101.0);
        both(1,"3 5 7 0 359999999910 arcn currentpoint"+ELEMENTS,3.0,-2.0,101.0);
        both(1,"3 5 7 0 -360 arc currentpoint"+ELEMENTS,10.0,5.0,101.0);
    }

    @Test void unrepresentablePathLengthRaisesLimitcheckBeforeAppending(){
        for(String tail:List.of("1e12 arc","-1e12 arcn")){
            both(1,"2 4 moveto { 5 7 3 0 "+tail+" } stopped { clear $error /errorname get /limitcheck eq } if currentpoint"+
                    ELEMENTS,true,2.0,4.0,100.0);
        }
    }

    @Test void constructionChargesEachCurveAndCannotCatchExecutionBudget(){
        var vm=new Interpreter(100).withLanguageLevel(LanguageLevel.of(3));
        var exhausted=assertThrows(IllegalArgumentException.class,
                ()->vm.executeObjects("{ 0 0 1 0 1e10 arc } stopped"));
        assertTrue(exhausted.getMessage().contains("execution limit"));
    }

    @Test void lateControlPointFailureRevertsPathAndCurrentPoint(){
        both(2,"-1 -1 11 11 setbbox 1 3 moveto { 0 0 10 0 180 arc } stopped "+
                "{ clear $error /errorname get /rangecheck eq } if currentpoint 2 4 lineto"+ELEMENTS,
                true,1.0,3.0,110.0);
    }

    @Test void compatibilityPreservesLegacyRadiusAndDegenerateTangentHandling(){
        var vm=new Interpreter(500);
        assertThrows(IllegalArgumentException.class,()->vm.executeObjects("0 0 -1 0 90 arc"));
        assertEquals(List.of(2.0,4.0,2.0,4.0),vm.executeObjects("2 4 moveto 2 4 5 6 1 arcto"));
    }
}
