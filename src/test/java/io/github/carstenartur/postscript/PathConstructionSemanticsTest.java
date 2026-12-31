package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static io.github.carstenartur.postscript.GraphicsModel.*;
import static org.junit.jupiter.api.Assertions.*;

/** Original probes for PLRM §§4.4 and 8.2, including emitted path structure. */
class PathConstructionSemanticsTest {
    private static Interpreter interpreter(int level){
        return new Interpreter(100_000).withLanguageLevel(LanguageLevel.of(level));
    }

    private static void both(Interpreter vm,String program,Object... result){
        assertEquals(List.of(result),vm.executeObjects(program),program);
        assertEquals(List.of(result),vm.executeStreaming(program),program);
    }

    @Test void strokeSeesExactlyOneCloseAndEachImplicitSubpath(){
        var origin=new Move(new Point(2,3));
        var end=new Close();
        var expected=List.of(origin,new Line(new Point(5,6)),end,
                origin,new Line(new Point(4,6)),end,
                origin,new Curve(new Point(3,5),new Point(5,7),new Point(7,9)));
        String source="""
                newpath closepath 1 1 moveto 2 3 moveto 5 6 lineto closepath closepath
                gsave newpath grestore 2 3 rlineto closepath
                10 20 translate 1 2 3 4 5 6 rcurveto stroke
                """;
        for(int level=1;level<=3;level++){
            var vm=interpreter(level);
            for(var page:List.of(vm.render(source),vm.renderStreaming(source)))
                assertEquals(expected,page.drawings().getFirst().path());
        }
    }

    @Test void rejectedCurvesNeverStartAPartialSubpath(){
        for(int level=2;level<=3;level++){
            var vm=interpreter(level);
            for(String operator:List.of("curveto","rcurveto")){
                for(int bad=0;bad<6;bad++){
                    String values="1 ".repeat(bad)+"9 "+"1 ".repeat(5-bad);
                    both(vm,"0 0 6 6 setbbox 2 3 moveto closepath { "+values+operator+
                            " } stopped { clear $error /errorname get /rangecheck eq } if "+
                            "{} {} {} { 99 } pathforall currentpoint",true,2d,3d,99d,2d,3d);
                }
            }
        }
    }

    @Test void offsetsRemainAccurateWhenTranslationExceedsCoordinatePrecision(){
        for(int level=1;level<=3;level++)
            both(interpreter(level),"""
                    2 3 moveto 1e20 -1e20 translate
                    1 1 rmoveto 1 2 rlineto 2 3 4 5 6 7 rcurveto
                    initmatrix {} {} {} {} pathforall
                    """,3d,4d,4d,6d,6d,9d,8d,11d,10d,13d);
    }

    @Test void allCallbacksAreCheckedBeforeEnumeration(){
        for(int level=1;level<=3;level++){
            var vm=interpreter(level);
            for(int slot=0;slot<4;slot++){
                String arguments="{} ".repeat(slot)+"{} noaccess "+"{} ".repeat(3-slot);
                both(vm,"{ "+arguments+"pathforall } stopped "+
                        "{ count 4 eq $error /errorname get /invalidaccess eq and } if "+
                        "/ok exch def clear ok",true);
            }
        }
    }

    @Test void protectedOutlinesSurviveClippingButDoNotAffectIndependentPaths(){
        var fonts=new FontMetricsProvider(){
            public Point advance(String name,String text){return new Point(500,0);}
            public boolean protectedOutlines(String name){return name.equals("Courier");}
            public List<Segment> outline(String name,String text){
                return List.of(new Move(new Point(0,0)),new Line(new Point(200,0)),
                        new Line(new Point(200,200)),new Close());
            }
        };
        String glyph="/Courier findfont 10 scalefont setfont 1 1 moveto (A) false charpath ";
        for(int level=1;level<=3;level++){
            var vm=new Interpreter(100_000,fonts).withLanguageLevel(LanguageLevel.of(level));
            for(String operation:List.of("","strokepath ","clip newpath clippath ")){
                both(vm,glyph+operation+"{ {} {} {} {} pathforall } stopped "+
                        "{ clear $error /errorname get /invalidaccess eq } if",true);
            }
            both(vm,"3 4 moveto gsave "+glyph+"grestore {} {} {} {} pathforall",3d,4d);
            both(vm,glyph+"fill 3 4 moveto {} {} {} {} pathforall",3d,4d);
            if(level>1){
                both(vm,glyph+"{ false upath } stopped { clear $error /errorname get /invalidaccess eq } if",true);
                both(vm,glyph.replace("Courier","Helvetica")+"{} {} {} {} pathforall count 4 gt /ok exch def clear ok",true);
            }
        }
    }

    @Test void pathResultsHonorTheOperandLimit(){
        for(int level=2;level<=3;level++){
            for(String command:List.of("1 2 3 4 5 6 7 currentpoint","1 2 3 4 5 pathbbox",
                    "1 2 3 4 {pop pop} {} {} {} pathforall")){
                both(interpreter(level),"<< /MaxOpStack 8 >> setuserparams 2 3 moveto 1 2 3 4 5 6 curveto "+
                        "{ "+command+" } stopped { clear $error /errorname get /stackoverflow eq } if",true);
            }
        }
    }

    @Test void pathsCanExceedTheTypicalAppendixBSizeWithinTheExecutionBudget(){
        String path="0 0 moveto 1500 {1 0 rlineto} repeat currentpoint";
        for(int level=1;level<=3;level++){
            both(interpreter(level),path,1500d,0d);
            var limited=new Interpreter(100).withLanguageLevel(LanguageLevel.of(level));
            var failure=assertThrows(IllegalArgumentException.class,()->limited.execute(path));
            assertTrue(failure.getMessage().contains("execution limit"));
        }
    }
}
