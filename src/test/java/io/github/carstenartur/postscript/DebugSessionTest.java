// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Set;

import static io.github.carstenartur.postscript.DebugSession.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/** Original synthetic programs exercising PLRM §§3.4–3.8, 3.10 and 4.2. */
class DebugSessionTest {
    private final Interpreter vm=new Interpreter(100000);

    private static Request until(int from,Access access,String key) {
        return new Request(100000,from,Set.of(),false,null,new Watch(access,key),-1);
    }
    private Stop end(String source) {
        try(var session=vm.debugger(source)){
            return session.seek(Request.at(100000));
        }
    }

    @Test void cursorReuseAndNestedReplayMatchUninstrumentedFrames() {
        for(String source:List.of("12 12 exch mul 2 div", "/sq {dup mul} bind def 3 sq 2 add",
                "save /a [3 4] def a 0 42 put a 0 get exch restore",
                "currentfile read Z pop 2 add", "2 {1 2 add pop} repeat true",
                "1 2 moveto 3 4 lineto stroke", "1 (x) add", "1 pop ]", "currentfile token 13 pop")){
            try(var session=vm.debugger(source)){
                for(int i=0;i<60;i++){
                    var actual=session.seek(Request.at(i));
                    var expected=vm.debug(source,i,-1);
                    assertEquals(expected,actual.frame(),source+" at "+i);
                    if(expected.next().isEmpty()||expected.failure()!=null)break;
                }
                assertFalse(session.seek(Request.at(0)).resumed());
                assertTrue(session.seek(Request.at(1)).resumed());
                var back=session.seek(Request.at(0));
                assertFalse(back.resumed());
                assertEquals(vm.debug(source,0,-1),back.frame());
            }
        }
    }

    @Test void originMovesWithTheSlotAndArithmeticHasTwoParents() {
        try(var session=vm.debugger("12 12 exch mul")){
            var swap=session.seek(Request.at(3)).trace();
            assertEquals(swap.before().entries().getFirst(),swap.after().entries().getLast());
            var product=session.seek(Request.at(4)).trace();
            assertEquals("mul",product.op());
            assertEquals(List.of(1,2),product.after().entries().getFirst().parents());
            assertEquals("144",product.after().entries().getFirst().value());
        }
    }

    @Test void shadowingAndWatchesFollowTheActiveDictionary() {
        String source="/x 3 def 1 dict begin /x 5 def x end x userdict /x undef 7";
        try(var session=vm.debugger(source)){
            var first=session.seek(until(0,Access.WRITE,"x"));
            assertEquals("write x",first.trace().reason());
            assertTrue(first.frame().hit());
            assertEquals("userdict",first.trace().events().getLast().scope());
            var second=session.seek(until(first.frame().step()+1,Access.WRITE,"x"));
            assertTrue(second.resumed());
            assertTrue(second.trace().binding().scope().startsWith("dict #"));
            assertEquals(source.indexOf("def x"),second.trace().binding().offset());
            assertEquals("5",second.trace().binding().value());
            var read=session.seek(until(second.frame().step()+1,Access.READ,"x"));
            assertEquals("read x",read.trace().reason());
            var left=session.seek(until(read.frame().step()+1,Access.SCOPE,"x"));
            assertEquals("leave x",left.trace().reason());
            assertEquals("3",left.trace().binding().value());
            var deleted=session.seek(until(left.frame().step()+1,Access.DELETE,"x"));
            assertEquals("delete x",deleted.trace().reason());
            assertEquals("3",deleted.trace().events().getLast().before());
            assertEquals("7",deleted.frame().next());
        }
    }

    @Test void namedAndStorageWatchesIncludeViewsAndOverlappingStrings() {
        for(String source:List.of("/x [1 2 3] def x 1 1 getinterval 0 4 put 8",
                "/x (abcd) def x 1 1 getinterval 0 90 put 8",
                "/x (abcd) def x 1 x 0 3 getinterval putinterval 8",
                "/x {1 2} def /x load 1 5 put 8")){
            try(var session=vm.debugger(source)){
                var match=session.seek(until(0,Access.MUTATE,"x"));
                assertEquals("8",match.frame().next(),source);
                assertEquals("mutate x",match.trace().reason(),source);
                int storage=match.trace().events().getLast().object();
                assertTrue(storage>0);
                assertEquals(match.frame(),session.seek(until(0,Access.MUTATE,"#"+storage)).frame());
            }
        }
    }

    @Test void restoreDropsProvenanceFromDiscardedDefinitions() {
        try(var session=vm.debugger("/x 1 def save /x 2 def restore x")){
            var stop=session.seek(until(0,Access.SCOPE,"*"));
            assertEquals("restore *",stop.trace().reason());
            assertEquals(-1,stop.trace().binding().offset());
            assertEquals("1",stop.trace().binding().value());
            assertEquals("0",stop.trace().memory().get("Save depth"));
        }
    }

    @Test void watchEvenOnLastInstructionAndKeepBoundedEventHistory() {
        try(var session=vm.debugger("/n 1 def")){
            var stop=session.seek(until(0,Access.WRITE,"*"));
            assertTrue(stop.frame().hit());
            assertEquals("",stop.frame().next());
        }
        var many=end("50 { /n 1 def } repeat");
        assertEquals(32,many.trace().events().size());
        assertTrue(many.trace().eventsTruncated());
    }

    @Test void protectedValuesAndErrorSites() {
        var hidden=end("/x (secret) noaccess def x true");
        assertFalse(hidden.trace().toString().contains("secret"));
        assertTrue(hidden.trace().after().entries().stream().anyMatch(e->
                e.value().equals("<restricted>") && e.objectId()==0 && e.length()==-1));
        var error=end("1 (x) add");
        assertTrue(error.trace().error().get("Message").contains("typecheck"));
        assertEquals("add",error.trace().error().get("Instruction"));
        assertEquals(2,error.trace().beforeCount());
        assertTrue(error.trace().input().containsKey("Root cursor"));
        assertTrue(error.trace().graphics().containsKey("Clip"));
        assertTrue(error.trace().fonts().containsKey("Glyphs"));
    }

    @Test void stepOverReplayAndEarlierBreakpoints() {
        String source="/inc {1 add} def 5 inc 7";
        try(var session=vm.debugger(source)){
            var step=session.seek(Request.at(4));
            assertEquals("inc",step.frame().next());
            var over=session.seek(new Request(99,5,Set.of(),false,null,Watch.NONE,0));
            assertTrue(over.resumed());
            assertEquals("7",over.frame().next());
            assertEquals(List.of("6"),over.frame().stack());
            var prior=session.seek(new Request(99,0,Set.of(0),false,null,Watch.NONE,-1));
            assertFalse(prior.resumed());
            assertEquals(0,prior.frame().step());
            var nested=session.seek(Request.at(5));
            assertEquals(1,nested.frame().procedures());
            assertTrue(session.seek(Request.at(6)).resumed());
        }
    }

    @Test void profilesAndDrawingsUseFreshCollectors() {
        try(var session=vm.debugger("1 2 3 4 rectfill")){
            session.seek(Request.at(2));
            var recorded=session.seek(new Request(99,0,Set.of(),true,ExecutionProfile.Condition.NONE,Watch.NONE,-1));
            assertFalse(recorded.resumed());
            assertEquals(1,recorded.drawings().size());
            assertEquals(recorded.frame(),recorded.profile().frame());
            assertFalse(session.seek(Request.at(3)).resumed());
        }
        for(var level:List.of(LanguageLevel.LEVEL_1,LanguageLevel.LEVEL_2,LanguageLevel.LEVEL_3)){
            try(var session=vm.withLanguageLevel(level).debugger("1 2 3 4 rectfill")){
                assertEquals(level==LanguageLevel.LEVEL_1, session.seek(Request.at(99)).frame().failure()!=null);
            }
        }
    }

    @Test void lifetimeAndBounds() {
        var session=vm.debugger("1");
        session.seek(Request.at(0));
        session.close();
        session.close();
        assertThrows(IllegalStateException.class,()->session.seek(Request.at(1)));
        assertThrows(IllegalArgumentException.class,()->Request.at(-1));
        assertThrows(IllegalArgumentException.class,()->new Watch(Access.WRITE,""));
        assertThrows(IllegalArgumentException.class,()->new Watch(Access.READ,"z".repeat(129)));
    }
    @Test void nestedResumePreservesEveryFrameAndErrorContext(){
        for(String body:List.of("dup mul","dup (oops) add","count execstack","1 add 2 mul")){
            String source="/inner { "+body+" } def /mid { inner 1 add } def /outer { mid mid } def 3 outer 7";
            try(var session=vm.debugger(source)){
                boolean nested=false;
                for(int i=0;i<60;i++){
                    var actual=session.seek(Request.at(i));
                    assertEquals(vm.debug(source,i,-1),actual.frame(),source+" step "+i);
                    if(i>0)assertTrue(actual.resumed());
                    nested|=actual.frame().procedures()==3;
                    if(actual.frame().next().isEmpty()||actual.frame().failure()!=null)break;
                }
                assertTrue(nested);
            }
        }
    }

    @Test void callbacksStillReplayAndEarlierBreakpointsRebuild(){
        String source="/inner {1 2 add} def /outer {inner 4} def 2 {outer} repeat";
        try(var session=vm.debugger(source)){
            for(int i=0;i<24;i++){
                var stop=session.seek(Request.at(i));
                assertEquals(vm.debug(source,i,-1),stop.frame());
                if(stop.frame().procedures()==3){
                    assertFalse(session.seek(Request.at(i+1)).resumed());
                    return;
                }
            }
            fail("expected nested callback");
        }
    }
}
