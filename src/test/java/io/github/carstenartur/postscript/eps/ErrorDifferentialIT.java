package io.github.carstenartur.postscript.eps;
import io.github.carstenartur.postscript.Interpreter;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ErrorDifferentialIT {
    @Test void errorCategories() throws Exception {
        var cases=new LinkedHashMap<String,String>();
        for(int i=1;i<=100;i++) {
            cases.put(i+" 0 div","undefinedresult");
            cases.put("-"+i+" sqrt","undefinedresult");
            cases.put("[0] "+i+" get","rangecheck");
            cases.put(i+" (x) add","typecheck");
            cases.put(i+" cleartomark","unmatchedmark");
        }
        Path dir=Files.createDirectories(Path.of("target/corpus"));
        Path source=dir.resolve("error-differential.ps"),out=dir.resolve("error-differential.txt");
        var script=new StringBuilder();
        for(String program:cases.keySet()) {
            script.append("mark { ").append(program)
                .append(" } stopped { $error /errorname get == $error /newerror false put } { (NOERROR) == } ifelse cleartomark\n");
        }
        Files.writeString(source,script);
        var process=new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),
            "-q","-dSAFER","-dBATCH","-dNOPAUSE","-dNODISPLAY",source.toAbsolutePath().toString())
            .redirectErrorStream(true).redirectOutput(out.toFile()).start();
        if(!process.waitFor(30,TimeUnit.SECONDS)) {process.destroyForcibly();fail("Ghostscript timeout");}
        assertEquals(0,process.exitValue(),Files.readString(out));
        var reference=Files.readAllLines(out);
        assertEquals(cases.size(),reference.size());
        var rows=new ArrayList<String>();
        rows.add("program\treference\tactual\tstatus");
        int index=0,failures=0;
        var interpreter=new Interpreter(1000);
        for(var entry:cases.entrySet()) {
            String expected=reference.get(index++).trim().replaceFirst("^/","");
            assertEquals(entry.getValue(),expected,entry.getKey());
            String actual="NOERROR";
            try {interpreter.executeObjects(entry.getKey());}
            catch(IllegalArgumentException ex) {actual=String.valueOf(ex.getMessage());}
            boolean ok=actual.equals(expected)||actual.startsWith(expected+":");
            if(!ok) failures++;
            rows.add(entry.getKey()+"\t"+expected+"\t"+actual+"\t"+(ok?"PASS":"FAIL"));
        }
        Files.write(dir.resolve("error-differential.tsv"),rows);
        System.out.println("Error differential cases: "+cases.size()+", failures: "+failures);
        assertEquals(0,failures,"See error-differential.tsv");
    }
}
