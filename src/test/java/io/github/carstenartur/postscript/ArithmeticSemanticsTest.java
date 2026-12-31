package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** PLRM 3rd ed. §§3.6.2, 8.2 and Appendix B. This VM uses 32-bit integers and double reals. */
class ArithmeticSemanticsTest {
    private static void both(String program){
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(100_000).withLanguageLevel(LanguageLevel.of(level));
            assertEquals(List.of(true),vm.executeObjects(program),program);
            assertEquals(List.of(true),vm.executeStreaming(program),program);
        }
    }

    @ParameterizedTest
    @ValueSource(strings={"2147483647 1 add","2147483647 -1 sub","65536 32768 mul",
            "-2147483648 abs","-2147483648 neg"})
    void promoteTheFirstPositiveIntegerOutsideRange(String expression){
        both(expression+" dup type /realtype eq exch 2147483648 eq and");
    }

    @Test void integerBoundaryAndDivision(){
        both("2147483647 0 sub type /integertype eq -2147483647 1 sub type /integertype eq and");
        both("-65536 32768 mul dup type /integertype eq exch -2147483648 eq and");
        both("-2147483648 -1 mod dup type /integertype eq exch 0 eq and");
        both("-2147483648 1 idiv dup type /integertype eq exch -2147483648 eq and");
        both("{ -2147483648 -1 idiv } stopped { -1 eq exch -2147483648 eq and "+
                "$error /errorname get /undefinedresult eq and } { false } ifelse");
    }

    @Test void aMissingOperandTakesPrecedenceOverAnInvalidType(){
        for(String operator:List.of("add","sub","mul","div","idiv","mod","atan","exp"))
            for(String operand:List.of("false","3.0"))
                both("{ "+operand+" "+operator+" } stopped { clear $error /errorname get /stackunderflow eq } { false } ifelse");
    }

    @Test void roundingAvoidsAnIntermediateHalfUnitAddition(){
        both("0.49999999999999994 round 0 eq");
        both("-0.5000000000000001 round -1 eq");
        both("4503599627370497.0 dup round eq");
        both("-4503599627370497.0 dup round eq");
        both("1e100 dup round eq");
    }

    @ParameterizedTest
    @ValueSource(strings={"1e308 1e308 add","-1e308 1e308 sub","1e308 10 mul","1e308 .1 div","2 1024 exp"})
    void overflowsAreLanguageErrors(String operation){
        both("{ "+operation+" } stopped { clear $error /errorname get /undefinedresult eq } { false } ifelse");
    }

    @Test void tinyResultsMayBecomeRealZero(){
        both("1e-200 1e-200 mul dup type /realtype eq exch 0 eq and");
        both("1e-200 1e200 div dup type /realtype eq exch 0 eq and");
        both("2 -1200 exp dup type /realtype eq exch 0 eq and");
    }

    @Test void negativeZeroOnTheAxesAndSmallQuadrantOffsets(){
        both("-0.0 1 atan 0 eq 1 -0.0 atan 90 eq and -0.0 -1 atan 180 eq and");
        both("180 sin 0 eq -540 sin 0 eq and 90 cos 0 eq and -450 cos 0 eq and");
        both("179.999999999 sin 0 gt 180.000000001 sin 0 lt and");
        both("89.999999999 cos 0 gt 90.000000001 cos 0 lt and");
    }
}
