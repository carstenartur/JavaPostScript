package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;

class PackedPathTest {
    @Test void roundTripAndIsolation(){
        List<Segment> expected=List.of(new Move(new Point(-0.0,2)),new Line(new Point(3,4)),
            new Curve(new Point(5,6),new Point(7,8),new Point(9,10)),new Close());
        var source=new ArrayList<>(expected);
        var packed=new PackedPath(source);
        source.clear();
        assertEquals(expected,packed);
        assertEquals(packed,expected);
        assertEquals(expected.hashCode(),packed.hashCode());
        assertThrows(UnsupportedOperationException.class,()->packed.set(0,new Close()));
        assertThrows(IndexOutOfBoundsException.class,()->packed.get(4));
    }
}
