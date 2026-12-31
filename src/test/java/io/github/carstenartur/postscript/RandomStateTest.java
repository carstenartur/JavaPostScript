package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Per-context generator state and failure recovery for PLRM §8.2. */
class RandomStateTest {
    @Test void overflowDoesNotConsumeTheNextNumber() {
        for (int level=2;level<=3;level++) {
            var vm=new Interpreter(100_000).withLanguageLevel(LanguageLevel.of(level));
            for (String op:List.of("rand","rrand")) {
                String program="""
                        << /MaxOpStack 8 >> setuserparams
                        37 srand /point rrand def
                        { 1 2 3 4 5 6 7 8 %s } stopped {
                            length 8 eq $error /errorname get /stackoverflow eq and
                            $error /command get /%s load eq and point rrand eq and
                        } { false } ifelse
                        """.formatted(op,op);
                assertEquals(List.of(true),vm.executeObjects(program),op);
                assertEquals(List.of(true),vm.executeStreaming(program),op);
            }
        }
    }

    @Test void separateJobsStartAtTheSamePosition() {
        for (int level=1;level<=3;level++) {
            var vm=new Interpreter(100_000).withLanguageLevel(LanguageLevel.of(level));
            var sequence=vm.compile("rrand rand rand");
            var expected=List.of(1d,16807d,282475249d);
            assertEquals(expected,vm.executeObjects(sequence));
            vm.executeStreaming("123 srand rand");
            assertEquals(expected,vm.executeObjects(sequence));
            assertEquals(expected,vm.executeStreaming("rrand rand rand"));
        }
    }
}
