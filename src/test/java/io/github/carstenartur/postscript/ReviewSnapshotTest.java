package io.github.carstenartur.postscript;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReviewSnapshotTest {
    @Test void relatedProbesRunAtTheCitedLevel() throws IOException {
        var probes=new HashSet<String>();
        for(String file:List.of("programs","graphics")){
            var lines=Files.readAllLines(Path.of("src/browser/test/"+file+".tsv"));
            for(String line:lines.subList(1,lines.size())){
                String[] fields=line.split("\t");
                for(String level:fields[1].split(","))probes.add(fields[0]+":"+level);
            }
        }
        var keys=new HashSet<String>();
        var rows=Files.readAllLines(Path.of("conformance/review-177.tsv"));
        for(String line:rows.subList(1,rows.size())){
            String[] fields=line.split("\t");
            assertEquals(7,fields.length,line);
            assertTrue(keys.add(fields[0]+":"+fields[1]),line);
            for(String id:fields[5].split(","))assertTrue(probes.contains(id+":"+fields[1]),line);
            assertFalse(fields[6].isBlank());
        }
        assertEquals(177,keys.size());
    }
}
