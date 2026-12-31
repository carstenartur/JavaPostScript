package io.github.carstenartur.postscript;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class IndexedNamesIT {
    @TempDir Path temp;

    @Test void systemNamesRoundTripThroughGhostscript() throws Exception {
        var ps=temp.resolve("indexed.ps");
        var expected=new StringBuilder();
        try(var stream=Files.newOutputStream(ps)){
            stream.write("1 setobjectformat\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            for(int mode=1;mode<=4;mode++){
                var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),10000);
                var vm=new Interpreter(100000,new PortableTrueType(),24000,10000,10000,null,null,files);
                var program=new StringBuilder().append(mode).append(" setobjectformat ");
                for(int index=0;index<=480;index++){
                    if(index>225&&index<256)continue;
                    String name=BinaryTokens.name(index);
                    program.append('(').append(name).append(") cvn 0 printobject ");
                    expected.append(name).append('\n');
                }
                vm.executeObjects(program.toString());
                byte[] bytes=files.output("%stdout");
                assertEquals(451*12,bytes.length);
                for(int offset=0;offset<bytes.length;offset+=12){
                    stream.write(bytes,offset,12);
                    stream.write(" 64 string cvs print (\\n) print\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                }
            }
        }
        var output=temp.resolve("decoded.txt");
        var process=new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),
            "-q","-dSAFER","-dBATCH","-dNOPAUSE","-dNODISPLAY",ps.toString())
            .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        if(!process.waitFor(30,TimeUnit.SECONDS)){process.destroyForcibly();fail("Ghostscript timeout");}
        assertEquals(0,process.exitValue(),Files.readString(output));
        assertEquals(expected.toString().lines().toList(),Files.readAllLines(output));
    }
}
