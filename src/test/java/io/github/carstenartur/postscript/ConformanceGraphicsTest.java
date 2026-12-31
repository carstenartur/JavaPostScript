package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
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

/** Sample interiors, away from antialiased edges. Coordinates start at the upper left. */
class ConformanceGraphicsTest {
    @TestFactory List<DynamicTest> graphics() throws IOException {
        var lines=Files.readAllLines(Path.of("src/browser/test/graphics.tsv"));
        assertEquals("id\tlevels\tsamples\tprogram",lines.getFirst());
        var ids=new HashSet<String>();
        var tests=new ArrayList<DynamicTest>();
        for(String row:lines.subList(1,lines.size())){
            String[] fields=row.split("\t",-1);
            assertEquals(4,fields.length,row);
            assertTrue(ids.add(fields[0]));
            assertTrue(Set.of("1","2","3","1,2","1,3","2,3","1,2,3").contains(fields[1]));
            for(String value:fields[1].split(",")){
                var level=LanguageLevel.of(Integer.parseInt(value));
                tests.add(DynamicTest.dynamicTest(level+" "+fields[0],()->check(level,fields[3],fields[2])));
            }
        }
        assertFalse(tests.isEmpty());
        return tests;
    }
    private static void check(LanguageLevel level,String source,String expected) throws IOException {
        var vm=new Interpreter(200_000,new PortableTrueType(),1_000_000,200_000,200_000,
                new PortableJpegDecoder(),null,null,new PortablePathResolver()).withLanguageLevel(level);
        var renderer=new Java2DRenderer(1,400);
        for(var page:List.of(vm.render(source),vm.renderStreaming(source))){
            var image=renderer.render(page,new Viewport(0,0,20,20));
            for(String sample:expected.split(" ")){
                String[] parts=sample.split(",");
                assertEquals(3,parts.length);
                assertTrue(parts[2].matches("[0-9a-f]{8}"));
                int actual=image.getRGB(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]));
                assertEquals(parts[2],"%08x".formatted(actual),sample);
            }
        }
    }
}
