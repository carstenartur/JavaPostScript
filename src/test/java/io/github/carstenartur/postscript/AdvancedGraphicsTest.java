package io.github.carstenartur.postscript;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AdvancedGraphicsTest {
    private final Interpreter i=new Interpreter(10000,new FontMetricsProvider(){
        public GraphicsModel.Point advance(String name,String text){return new GraphicsModel.Point(text.length()*500,0);}
        public List<GraphicsModel.Segment> outline(String name,String text){return List.of();}
    });
    @Test void tangentArc(){
        var values=i.execute("0 0 moveto 10 0 10 10 2 arcto currentpoint");
        double[] expected={8,0,10,2,10,2};
        assertEquals(expected.length,values.size());
        for(int j=0;j<expected.length;j++)assertEquals(expected[j],values.get(j),1e-8);
    }
    @Test void pathCallbacksAndReverse(){
        assertEquals(List.of(30.0,30.0,20.0,20.0,10.0,10.0,10.0,0.0,0.0,0.0,77.0),
                i.execute("0 0 moveto 10 0 lineto 10 10 lineto closepath 20 20 moveto 30 30 lineto reversepath {} {} {} {77} pathforall"));
        assertEquals(List.of(1.0,2.0,3.0,4.0),i.execute("2 2 scale 1 2 moveto 3 4 lineto {newpath} {} {} {} pathforall"));
    }
    @Test void flattenedCurves(){
        var path=i.render("0.5 setflat 0 0 moveto 0 20 10 20 10 0 curveto flattenpath stroke").drawings().getFirst().path();
        assertTrue(path.size()>3);
        assertFalse(path.stream().anyMatch(GraphicsModel.Curve.class::isInstance));
        assertEquals(new GraphicsModel.Line(new GraphicsModel.Point(10,0)),path.getLast());
    }
    @Test void copyAndRestore(){
        assertEquals(2,i.renderPages("0 0 10 10 rectfill copypage 1 1 2 2 rectfill showpage").size());
        assertEquals(1,i.renderPages("0 0 10 10 rectfill copypage").size());
        assertEquals(List.of(0.0),i.execute("0 setgray gsave 1 setgray gsave .5 setgray grestoreall currentgray"));
    }
    @Test void spacedText(){
        String font="/Helvetica 10 selectfont 0 0 moveto ";
        assertEquals(List.of(12.0,4.0),i.execute(font+"1 2 (ab) ashow currentpoint"));
        assertEquals(List.of(13.0,2.0),i.execute(font+"3 2 97 (ab) widthshow currentpoint"));
        assertEquals(List.of(15.0,6.0),i.execute(font+"3 2 97 1 2 (ab) awidthshow currentpoint"));
        assertEquals(List.of(9.0,0.0),i.execute(font+"(ab) [4 5] xshow currentpoint"));
        assertEquals(List.of(0.0,9.0),i.execute(font+"(ab) [4 5] yshow currentpoint"));
        assertEquals(List.of(6.0,8.0),i.execute(font+"(ab) [2 3 4 5] xyshow currentpoint"));
    }
    @Test void textCallbacks(){
        String font="/Helvetica 10 selectfont 0 0 moveto ";
        assertEquals(List.of(97.0,98.0,10.0,0.0),i.execute(font+"{} (ab) kshow currentpoint"));
        assertEquals(List.of(97.0,5.0,0.0,98.0,5.0,0.0,0.0,0.0),i.execute(font+"{} (ab) cshow currentpoint"));
    }
    @Test void encodedType3(){
        String font="/enc 256 array def enc 65 /A put /Demo << /FontType 3 /FontMatrix [.1 0 0 .1 0 0] /Encoding enc /BuildGlyph {pop pop 10 0 setcharwidth 0 0 moveto 10 0 lineto 10 10 lineto closepath fill} >> definefont setfont ";
        assertEquals(List.of(2.0,0.0),i.execute(font+"(AA) stringwidth"));
        assertEquals(List.of(4.0,4.0),i.execute(font+"2 4 moveto (AA) show currentpoint"));
        assertEquals(0,i.render(font+"(AA) stringwidth pop pop").drawings().size());
        assertEquals(2,i.render(font+"2 4 moveto (AA) show").drawings().size());
        assertEquals(2,i.render(font.replace("/BuildGlyph","/BuildChar")+"2 4 moveto (AA) show").drawings().size());
    }
    @Test void characterPath(){
        var interpreter=new Interpreter(10000,new FontMetricsProvider(){
            public GraphicsModel.Point advance(String name,String text){return new GraphicsModel.Point(text.length()*500,0);}
            public List<GraphicsModel.Segment> outline(String name,String text){return List.of(new GraphicsModel.Move(new GraphicsModel.Point(0,0)),new GraphicsModel.Line(new GraphicsModel.Point(400,0)),new GraphicsModel.Line(new GraphicsModel.Point(400,800)),new GraphicsModel.Close());}
        });
        String ps="/Helvetica 10 selectfont 1 2 moveto (A) false charpath ";
        assertEquals(List.of(6.0,2.0),interpreter.execute(ps+"currentpoint"));
        assertEquals(1,interpreter.render(ps+"fill").drawings().size());
    }
}
