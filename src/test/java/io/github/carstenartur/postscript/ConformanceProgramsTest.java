package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.PortableSvg;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import static org.junit.jupiter.api.Assertions.*;

/** The same independent programs run against the current JavaScript and Wasm GC build. */
class ConformanceProgramsTest {
    private static final int BUDGET=200_000;
    private static final String MARK="initgraphics newpath 2 3 moveto 9 3 lineto 9 7 lineto closepath fill";
    private static final String CHECK="\ncount 1 eq { true eq } { clear false } ifelse { "+MARK+" } if";

    @TestFactory List<DynamicTest> programs() throws IOException {
        var lines=Files.readAllLines(Path.of("src/browser/test/programs.tsv"));
        assertEquals("id\tlevels\tkind\tprogram",lines.getFirst());
        var ids=new HashSet<String>();
        var kinds=new HashSet<String>();
        var tests=new ArrayList<DynamicTest>();
        for(String row:lines.subList(1,lines.size())){
            String[] fields=row.split("\t",-1);
            assertEquals(4,fields.length,row);
            String id=fields[0],source=fields[3];
            assertTrue(id.matches("[a-z][a-z0-9.-]+")&&ids.add(id),id);
            assertTrue(Set.of("1","2","3","1,2","1,3","2,3","1,2,3").contains(fields[1]),id);
            assertTrue(Set.of("positive","negative").contains(fields[2]),id);
            assertTrue(!source.isBlank()&&source.chars().allMatch(c->c>=32&&c<=126),id);
            for(String value:fields[1].split(",")){
                LanguageLevel level=LanguageLevel.of(Integer.parseInt(value));
                kinds.add(value+fields[2]);
                tests.add(DynamicTest.dynamicTest(level+" "+id,()->check(level,source)));
            }
        }
        assertEquals(6,kinds.size(),"Include positive and negative programs at every level");
        return tests;
    }

    private static void check(LanguageLevel level,String source){
        var vm=new Interpreter(BUDGET,new PortableTrueType(),1_000_000,BUDGET,BUDGET,
                new PortableJpegDecoder()).withLanguageLevel(level);
        assertEquals(List.of(true),vm.executeObjects(source));
        assertEquals(List.of(true),vm.executeStreaming(source));
        String mark=render(level,MARK);
        assertTrue(mark.contains("<path "));
        assertEquals(mark,render(level,source+CHECK));
    }
    private static String render(LanguageLevel level,String ps){
        return PortableSvg.render(ps,BUDGET,0,0,20,20,new PortableTrueType(),null,
                Interpreter.MaskSampling.HONOR_HINT,level);
    }
}
