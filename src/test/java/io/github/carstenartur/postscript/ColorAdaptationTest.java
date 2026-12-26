package io.github.carstenartur.postscript;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ColorAdaptationTest {
    private static final String PASS="{5 1 roll pop pop pop pop}";
    private static final String PS="<< /ColorRenderingType 1 /WhitePoint [.8 1 1] /MatrixPQR [2 0 0 0 1 0 0 0 1] "+
            "/TransformPQR [{2 index 3 get mul 4 index 3 get div 5 1 roll pop pop pop pop} "+PASS+" "+PASS+"] >> setcolorrendering "+
            "[/CIEBasedABC << /WhitePoint [1 1 1] >>] setcolorspace .4 .3 .2 setcolor 0 0 3 3 rectfill";
    private final Interpreter vm=new Interpreter(100000,new PortableTrueType());
    @Test void unequalWhite(){
        var rgb=vm.render(PS).drawings().getFirst().color();
        assertEquals(.32,rgb.red(),1e-10);
        assertEquals(.3,rgb.green(),1e-10);
        assertEquals(.2,rgb.blue(),1e-10);
        var clipped=vm.render(PS.replace("/TransformPQR","/RangePQR [0 .5 0 1 0 1] /TransformPQR")).drawings().getFirst().color();
        assertEquals(.25,clipped.red(),1e-10);
    }
    @Test void fourChannelRenderTable(){
        var table="/RenderTable [2 1 1 [<00000000> <ff000000>] 4 {dup mul} {} {} {}] ";
        var ps=PS.replace("/TransformPQR",table+"/TransformPQR");
        var rgb=vm.render(ps).drawings().getFirst().color();
        assertEquals(1-.32*.32,rgb.red(),1e-10);
        assertEquals(1,rgb.green(),1e-10);
        assertEquals(1,rgb.blue(),1e-10);
        assertThrows(IllegalArgumentException.class,()->vm.render(ps.replace("<ff000000>","<ff0000>")));
    }
    @Test void rejectSingularMatrixAndInvalidCode(){
        assertThrows(IllegalArgumentException.class,()->vm.render(PS.replace("[2 0 0","[0 0 0")));
        assertThrows(IllegalArgumentException.class,()->vm.render(PS.replace("3 get","6 get")));
        assertThrows(IllegalArgumentException.class,()->vm.render(PS.replace("3 get","currentfile")));
    }
}
