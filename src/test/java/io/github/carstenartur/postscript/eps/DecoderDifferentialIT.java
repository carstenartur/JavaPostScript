package io.github.carstenartur.postscript.eps;

import io.github.carstenartur.postscript.Interpreter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Independent encoder/decoder comparison against Ghostscript's public PS operators. */
class DecoderDifferentialIT {
    @TempDir Path temp;
    @Test void lzwCodeWidthTransitionsAndDictionaryResets() throws Exception {
        byte[] raw=new byte[6000];new Random(314159).nextBytes(raw);
        for(int early:new int[]{0,1}){
            String options="<< /EarlyChange "+early+" >>";
            Path out=temp.resolve("encoded-"+early),log=temp.resolve("gs-"+early+".log");
            var process=new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),"-q","-dSAFER","-dNODISPLAY","-dBATCH","-dNOPAUSE","-")
                .redirectOutput(out.toFile()).redirectError(log.toFile()).start();
            try(var source=process.getOutputStream()){
                source.write(("(%stdout) (w) file "+options+" /LZWEncode filter dup <"+HexFormat.of().formatHex(raw)+"> writestring closefile\n").getBytes(StandardCharsets.US_ASCII));
            }
            if(!process.waitFor(30,TimeUnit.SECONDS)){process.destroyForcibly();fail("Ghostscript encoding timeout");}
            assertEquals(0,process.exitValue(),Files.readString(log));
            String ps="<"+HexFormat.of().formatHex(Files.readAllBytes(out))+"> "+options+" /LZWDecode filter "+raw.length+" string readstring pop";
            var actual=new Interpreter(100_000).executeStreaming(ps).getFirst().toString().getBytes(StandardCharsets.ISO_8859_1);
            assertArrayEquals(raw,actual,"EarlyChange "+early);
        }
    }
}
