package io.github.carstenartur.postscript.eps;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.render.PdfRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PdfDifferentialIT {
    @TempDir Path temp;
    private void raster(Path source,Path output) throws Exception {
        var log=temp.resolve(output.getFileName()+".log");
        var process=new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),"-q","-dSAFER","-dBATCH","-dNOPAUSE","-sDEVICE=png16m","-r72","-g40x40","-dFIXEDMEDIA","-dGraphicsAlphaBits=1","-dTextAlphaBits=1","-sOutputFile="+output,source.toString())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if(!process.waitFor(30,TimeUnit.SECONDS)){process.destroyForcibly();fail("Ghostscript timeout");}
        assertEquals(0,process.exitValue(),Files.readString(log));
    }
    @Test void vectorAndRasterOrientation() throws Exception {
        String body="1 1 1 setrgbcolor 0 0 40 40 rectfill 0 0 1 setrgbcolor 0 0 10 10 rectfill "
                +"gsave 10 20 translate 20 20 scale 2 2 8 [2 0 0 -2 0 2] <FF000000FF000000FFFFFF00> false 3 colorimage grestore "
                +"gsave 20 0 translate 20 10 scale 0 0 0 setrgbcolor 2 1 true [2 0 0 -1 0 1] <80> imagemask grestore "
                +"gsave 0 10 10 10 rectclip 1 0 0 setrgbcolor 0 10 20 10 rectfill grestore showpage";
        var ps=temp.resolve("reference.ps");Files.writeString(ps,"%!PS\n"+body);
        var pdf=temp.resolve("candidate.pdf");Files.write(pdf,new PdfRenderer().render(new Interpreter(10000).render(body),new Viewport(0,0,40,40)));
        var a=temp.resolve("a.png");var b=temp.resolve("b.png");raster(ps,a);raster(pdf,b);
        var reference=ImageIO.read(a.toFile());var candidate=ImageIO.read(b.toFile());
        int different=0;
        for(int y=0;y<40;y++)for(int x=0;x<40;x++)if(reference.getRGB(x,y)!=candidate.getRGB(x,y))different++;
        assertEquals(0,different,"nonmatching pixels");
    }
}
