package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;

class PackedPathTest {
    @Test void builderGrowthAndSnapshotIsolation(){
        var builder=new PackedPath.Builder();
        builder.move(0,0);
        for(int i=0;i<100;i++)builder.line(i,-i);
        var first=builder.snapshot();
        builder.curve(1,2,3,4,5,6);
        builder.close();
        var second=builder.snapshot();
        assertEquals(101,first.size());
        assertEquals(103,second.size());
        assertEquals(first,second.subList(0,101));
        assertEquals(new Curve(new Point(1,2),new Point(3,4),new Point(5,6)),second.get(101));
        assertEquals(new Close(),second.get(102));
    }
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
