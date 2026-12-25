package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.GraphicsModel.*;

class PackedPathTest {
    @Test void rendererEquivalence(){
        var source=List.<Segment>of(new Move(new Point(1,1)),new Line(new Point(8,1)),
            new Curve(new Point(9,2),new Point(9,8),new Point(1,8)),new Close());
        var packed=new PackedPath(source);
        var color=new Color(0.2,0.4,0.6);
        var matrix=Matrix.identity();
        var a=new Page(List.of(new Drawing(source,Paint.FILL,color,1,matrix)));
        var b=new Page(List.of(new Drawing(packed,Paint.FILL,color,1,matrix)));
        assertSame(packed,b.drawings().getFirst().path());
        assertSame(packed,new Clip(packed,false,null).path());
        var viewport=new io.github.carstenartur.postscript.render.Viewport(0,0,10,10);
        var svg=new io.github.carstenartur.postscript.render.SvgRenderer();
        assertEquals(svg.render(a,viewport),svg.render(b,viewport));
        var raster=new io.github.carstenartur.postscript.render.Java2DRenderer(1,1000);
        var ia=raster.render(a,viewport);
        var ib=raster.render(b,viewport);
        assertArrayEquals(ia.getRGB(0,0,10,10,null,0,10),ib.getRGB(0,0,10,10,null,0,10));
    }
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
