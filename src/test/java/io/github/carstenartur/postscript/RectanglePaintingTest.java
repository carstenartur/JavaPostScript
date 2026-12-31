package io.github.carstenartur.postscript;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RectanglePaintingTest {
    @Test void penTransformLeavesCoordinatesAndFollowingDrawingsAlone(){
        for(int level=2;level<=3;level++){
            var vm=new Interpreter(10000).withLanguageLevel(LanguageLevel.of(level));
            var drawings=vm.render("2 3 translate 1 1 4 4 [3 0 0 5 7 11] rectstroke 1 1 4 4 rectstroke").drawings();
            var first=drawings.getFirst();
            var second=drawings.getLast();
            assertEquals(2,drawings.size());
            assertEquals(first.path(),second.path());
            assertEquals(new GraphicsModel.Matrix(3,0,0,5,9,14),first.strokeMatrix());
            assertEquals(new GraphicsModel.Matrix(1,0,0,1,2,3),second.strokeMatrix());
        }
    }

    @Test void floatingPointRectanglesRespectByteOrder(){
        var vm=new Interpreter(10000).withLanguageLevel(LanguageLevel.LEVEL_3);
        var drawings=vm.render("""
            <953000043f800000400000004040000040800000> rectfill
            <95b004000000803f000000400000404000008040> rectfill
            1 2 3 4 rectfill
            """).drawings();
        assertEquals(3,drawings.size());
        for(var drawing:drawings)assertEquals(drawings.getLast().path(),drawing.path());
    }
}
