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
    @Test void externalDecoderReadsCompressedRowsAndRecognizesEndMarkers() throws Exception {
        byte[] raw=new byte[12000];new Random(782).nextBytes(raw);
        String data=HexFormat.of().formatHex(raw);
        for(String codec:new String[]{"LZW","Flate"}){
            for(String options:new String[]{codec.equals("LZW")?"/EarlyChange 0":"",
                    "/Predictor 2 /Columns 40 /Colors 3","/Predictor 15 /Columns 40 /Colors 3"}){
                String params="<< "+options+" >>";
                String ps="/s 19000 string def s "+params+" /"+codec+
                        "Encode filter dup <"+data+"> writestring closefile s";
                var encoded=new Interpreter(500_000).executeStreaming(ps).getFirst().toString()
                        .getBytes(StandardCharsets.ISO_8859_1);
                // One extra byte requested to exercise EOD, leaving any string padding unread.
                String decode="<"+HexFormat.of().formatHex(encoded)+"> "+params+" /"+codec+
                        "Decode filter 12001 string readstring pop (%stdout) (w) file exch writestring\n";
                Path out=temp.resolve("decoded"),log=temp.resolve("decoder.log");
                var process=new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),
                        "-q","-dSAFER","-dNODISPLAY","-dBATCH","-dNOPAUSE","-")
                        .redirectOutput(out.toFile()).redirectError(log.toFile()).start();
                try(var source=process.getOutputStream()){
                    source.write(decode.getBytes(StandardCharsets.US_ASCII));
                }
                if(!process.waitFor(30,TimeUnit.SECONDS)){process.destroyForcibly();fail("Ghostscript decoding timeout");}
                assertEquals(0,process.exitValue(),Files.readString(log));
                assertArrayEquals(raw,Files.readAllBytes(out),codec+" "+options);
            }
        }
    }
}
