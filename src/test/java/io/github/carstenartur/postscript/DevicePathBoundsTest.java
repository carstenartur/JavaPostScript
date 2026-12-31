package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic paths derived from PLRM 3rd ed., §8.2 (pathbbox, setbbox and upath). */
class DevicePathBoundsTest {
    private final Interpreter vm = new Interpreter(100_000);

    private void check(String program, Object... stack) {
        assertEquals(List.of(stack), vm.executeObjects(program), program);
        assertEquals(List.of(stack), vm.executeStreaming(program), program);
    }

    @Test void transformsTheDeviceRectangleBackToUserSpace() {
        // Device segment (0,0) to (11,8). Inverse shear maps x to x-y.
        check("[1 0 1 1 0 0] concat 0 0 moveto 3 8 lineto pathbbox", -8d, 0d, 11d, 8d);
        check("0 0 moveto 11 8 lineto [1 0 1 1 0 0] concat pathbbox", -8d, 0d, 11d, 8d);
        check("0 0 moveto -2 5 11 8 4 0 curveto [1 0 1 1 0 0] concat pathbbox",
                -10d, 0d, 11d, 8d);
    }

    @Test void realResultsAndTrailingMove() {
        check("4 5 moveto pathbbox", 4d, 5d, 4d, 5d);
        check("4 5 moveto pathbbox 4 array astore {type /realtype eq} forall", true, true, true, true);
        check("1 2 moveto 3 8 lineto 1000 500 moveto pathbbox currentpoint",
                1d, 2d, 3d, 8d, 1000d, 500d);
        check("1 2 moveto 3 8 lineto closepath 1000 500 moveto pathbbox",
                1d, 2d, 3d, 8d);
    }

    @Test void exportedUserPathEnclosesTrailingMove() {
        check("1 2 moveto 3 8 lineto 1000 500 moveto false upath dup 2 get exch 3 get", 1000d, 500d);
        check("1 2 moveto 3 8 lineto 1000 500 moveto true upath newpath uappend currentpoint",
                1000d, 500d);
    }

    @Test void declarationsUseDeviceCoordinatesAndAccumulate() {
        check("[1 0 1 1 0 0] concat 0 0 3 8 setbbox 1 1 moveto pathbbox", -8d, 0d, 11d, 8d);
        check("[1 0 1 1 0 0] concat 0 0 3 8 setbbox initmatrix 10 1 moveto pathbbox",
                0d, 0d, 11d, 8d);
        check("1 2 3 4 setbbox -5 1 2 20 setbbox 1 2 moveto pathbbox", -5d, 1d, 3d, 20d);
        check("0 0 4 4 setbbox 1 2 moveto gsave -1 -2 5 6 setbbox grestore pathbbox " +
                "newpath 100 100 moveto pathbbox", 0d, 0d, 4d, 4d, 100d, 100d, 100d, 100d);
    }

    @Test void checksEveryPathCoordinateAndPreservesCurrentPointOnError() {
        for (String append : List.of("15 1 moveto", "-2 9 lineto", "3 4 11 1 2 3 curveto",
                "11 0 8 8 1 2 curveto", "1 1 2 2 7 11 curveto", "9 0 rlineto", "10 0 translate 1 1 moveto")) {
            String program = "0 0 10 10 setbbox 2 2 moveto " + append;
            var failure = assertThrows(IllegalArgumentException.class, () -> vm.execute(program), program);
            assertTrue(failure.getMessage().contains("rangecheck"), program);
        }
        check("0 0 10 10 setbbox 2 2 moveto {3 4 11 1 2 3 curveto} stopped " +
                "{clear $error /errorname get /rangecheck eq currentpoint} if", true, 2d, 2d);
        check("0 0 10 10 setbbox 0 0 moveto 10 10 lineto 20 20 2 2 rectfill pathbbox", 0d, 0d, 10d, 10d);
    }

    @Test void explicitBoundsSurvivePathTransformationsAndCheckArcControls() {
        check("0 0 10 10 setbbox 5 5 5 0 360 arc flattenpath reversepath pathbbox", 0d, 0d, 10d, 10d);
        // The quarter-circle endpoints fit, but the control points are above y=4.
        check("-5 0 5 4 setbbox {0 0 5 45 135 arc} stopped " +
                "{clear $error /errorname get /rangecheck eq} if", true);
    }

    @Test void userPathConstraintIsScopedToOneAppend() {
        String first="{0 0 10 10 setbbox 1 2 moveto 3 4 lineto} uappend ";
        check(first+"100 200 moveto currentpoint", 100d, 200d);
        check(first+"100 200 lineto pathbbox", 0d, 0d, 100d, 200d);
        check(first+"{{11 15 20 25 setbbox 12 16 moveto 1 2 lineto} uappend} stopped " +
                "{clear $error /errorname get /rangecheck eq currentpoint pathbbox} if",
                true, 3d, 4d, 0d, 0d, 10d, 10d);
        check("0 0 2 2 setbbox 1 1 moveto " + first +
                "{5 7 moveto} stopped {clear $error /errorname get /rangecheck eq} if", true);
    }

    @Test void rejectsMalformedOrdinaryAndEncodedUserPathHeaders() {
        for (String path : List.of(
                "{0 0 moveto 1 1 lineto}",
                "{ucache ucache 0 0 4 4 setbbox}",
                "{0 0 4 4 setbbox ucache}",
                "{0 0 4 4 setbbox 0 0 5 5 setbbox}",
                "[[1 1] <01>]",
                "[[0 0 4 4] <0b0b00>]",
                "[[0 0 4 4] <220b00>]",
                "[[0 0 4 4] <000b>]",
                "[[0 0 4 4 0 0 5 5] <0000>]",
                "[[0 0 4 4] <0021>]")) {
            check("2 3 moveto {" + path + " uappend} stopped " +
                    "{clear $error /errorname get /typecheck eq currentpoint} if", true, 2d, 3d);
        }
        check("[[0 0 4 4 1 1 2 2 3 3] <0b00012203>] uappend currentpoint", 3d, 3d);
    }

    @Test void roundsOnlyTheTemporaryDeviceTranslation() {
        check(".25 .75 translate {0 0 10 10 setbbox 1 2 moveto 3 4 lineto} uappend " +
                "currentpoint 0 0 transform initmatrix currentpoint", 2.75d, 4.25d, .25d, .75d, 3d, 5d);
        check(".25 .75 translate 1 1 moveto {{0 0 2 2 setbbox 4 4 moveto} uappend} stopped " +
                "{clear 0 0 transform currentpoint} if", .25d, .75d, 1d, 1d);
    }

    @Test void boundedUserPathsAccumulateOnAppend() {
        check("{0 0 10 10 setbbox 1 2 moveto 3 4 lineto} uappend " +
                "{11 15 20 25 setbbox 12 16 moveto 18 21 lineto} uappend pathbbox",
                0d, 0d, 20d, 25d);
    }
}
