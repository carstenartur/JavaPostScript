// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.carstenartur.postscript.DebugSession.*;

/** Synthetic PLRM §§3.5, 3.8, 3.9, 4.4, 4.7 and 5 callback programs. */
class CallbackResumeTest {
    private final AtomicInteger measurements=new AtomicInteger();
    private final Interpreter vm=new Interpreter(100000,new FontMetricsProvider(){
        @Override public List<GraphicsModel.Segment> outline(String name,String text){return List.of();}
        @Override public GraphicsModel.Point advance(String name,String text){
            measurements.incrementAndGet();
            return new GraphicsModel.Point(500*text.length(),0);
        }
    },100000,1000,1000,null,null,new VirtualFileSystem(
            Map.of("first",new byte[0],"last",new byte[0]),Set.of(),128));
    private static final String FONT="/Courier findfont 10 scalefont setfont 0 0 moveto ";

    private void compare(String source,boolean portable,boolean expectError){
        try(var session=portable?vm.portableDebugger(source):vm.debugger(source)){
            boolean nested=false;
            for(int i=0;i<160;i++){
                var stop=session.seek(Request.at(i));
                String at=source+" step "+i+" portable="+portable;
                assertEquals(vm.debug(source,i,-1),stop.frame(),at);
                assertEquals(i>0,stop.resumed(),at);
                nested|=stop.frame().procedures()>0;
                if(stop.frame().failure()!=null||stop.frame().next().isEmpty()){
                    assertTrue(nested,at+" "+stop.frame().failure());
                    assertEquals(expectError,stop.frame().failure()!=null,at);
                    return;
                }
            }
            fail(source);
        }
    }

    @Test void everyPortableStopMatchesFreshExecution(){
        for(String program:List.of(
                "/inner {1 add} bind def /outer {2 {inner} repeat} bind def 0 3 {outer} repeat",
                "0 3 -1 1 {add} for 0.5 0.25 1 {add} for",
                "0 {1 add dup 3 eq {exit} if} loop 9",
                "2 {1 {exit} repeat true {1} {2} ifelse} repeat {3} exec",
                "/a [1 2] def a {a 1 4 put 1 add} forall",
                "(xy) {1 add} forall << /a 1 /b 2 >> {exch pop} forall",
                "0 0 moveto 1 1 lineto 2 2 3 3 4 4 curveto closepath {newpath add} {add} {add} {7} pathforall",
                "(*) {length} 20 string filenameforall",
                "(*) {length exit} 64 string /ColorSpaceFamily resourceforall",
                "(*) {1 add} 64 string /FontType resourceforall",
                FONT+"{pop pop 1 2 rmoveto} (ABC) kshow currentpoint",
                FONT+"{pop pop pop /Courier findfont setfont exit} (ABC) cshow currentfont /FontName get",
                "<< /FormType 1 /BBox [0 0 6 6] /Matrix matrix /PaintProc {pop 2 setlinewidth} >> execform currentlinewidth",
                "2 {1 2 add} repeat")){
            compare(program,false,false);
            compare(program,true,false);
        }
    }

    @Test void nestedErrorRetainsSourceAndCallChain(){
        for(boolean portable:List.of(false,true))compare("1 {1 (bad) add} repeat",portable,true);
    }

    @Test void liveScopesPreserveHandlersImagesAndNestedCursors(){
        for(String source:List.of("2 { {1 stop 2} stopped } repeat", "{1 (bad) add} stopped",
                "<< /BeginPage {pop} /EndPage {pop pop false} >> setpagedevice showpage",
                "1 1 true [1 0 0 -1 0 1] {1 pop <80>} imagemask",
                "2 { (1 2 add) cvx exec } repeat", "2 {save 1 pop restore} repeat"))
            compare(source,false,false);
    }

    @Test void watchVisitsEachWriteOnceAndBackwardSeekRestarts(){
        String source="/x 0 def 3 {/x x 1 add def x pop} repeat x";
        var watch=new Watch(Access.WRITE,"x");
        for(boolean portable:List.of(false,true)){
            try(var session=portable?vm.portableDebugger(source):vm.debugger(source)){
                int from=0;
                for(int value=0;value<=3;value++){
                    var stop=session.seek(new Request(1000,from,Set.of(),false,null,watch,-1));
                    assertEquals(value>0,stop.resumed());
                    assertEquals("write x",stop.trace().reason());
                    assertEquals(Integer.toString(value),stop.trace().events().getLast().after());
                    from=stop.frame().step()+1;
                }
                var earlier=session.seek(new Request(1000,0,Set.of(source.indexOf("1 add")),false,null,Watch.NONE,-1));
                assertFalse(earlier.resumed());
                assertEquals(List.of("0","/x"),earlier.frame().stack());
                var end=session.seek(Request.at(1000));
                assertTrue(end.resumed());
                assertEquals(List.of("3"),end.frame().stack());
            }
        }
    }

    @Test void hostFailureReleasesTheWorkerAndPreservesTheCause(){
        var failure=new IllegalStateException("unavailable metrics");
        var interpreter=new Interpreter(100000,(name,text)->{throw failure;});
        try(var session=interpreter.debugger(FONT+"(A) stringwidth")){
            session.seek(Request.at(1));
            var thrown=assertThrows(java.util.concurrent.CompletionException.class,
                    ()->session.seek(Request.at(1000)));
            assertSame(failure,thrown.getCause());
            assertFalse(session.seek(Request.at(1)).resumed());
        }
    }

    @Test void completedHostCallsAreNeverRepeatedOrAdvancedOnClose(){
        for(boolean portable:List.of(false,true)){
            String source=FONT+"(A) stringwidth 3 {1 2 add pop} repeat (BC) stringwidth";
            try(var session=portable?vm.portableDebugger(source):vm.debugger(source)){
                var first=session.seek(new Request(1000,0,Set.of(source.indexOf("1 2")),false,null,Watch.NONE,-1));
                assertTrue(first.frame().hit());
                int count=measurements.get();
                assertTrue(count>0);
                for(int i=1;i<=9;i++)assertTrue(session.seek(Request.at(first.frame().step()+i)).resumed());
                assertEquals(count,measurements.get());
                measurements.set(0);
            }
            assertEquals(0,measurements.get());
        }
    }
}
