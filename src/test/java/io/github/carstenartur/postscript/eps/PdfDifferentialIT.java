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
    private void raster(Path source,Path output,String device) throws Exception {
        var log=temp.resolve(output.getFileName()+".log");
        var process=new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),"-q","-dSAFER","-dBATCH","-dNOPAUSE","-sDEVICE="+device,"-r72","-g40x40","-dFIXEDMEDIA","-dGraphicsAlphaBits=1","-dTextAlphaBits=1","-sOutputFile="+output,source.toString())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if(!process.waitFor(30,TimeUnit.SECONDS)){process.destroyForcibly();fail("Ghostscript timeout");}
        assertEquals(0,process.exitValue(),Files.readString(log));
    }
    @Test void nativeProcessChannels() throws Exception {
        compareChannels("40 40 scale 2 2 8 [2 0 0 -2 0 2] <ff00000000ff00000000ff00000000ff> false 4 colorimage showpage");
    }
    @Test void spotStencilDoesNotLeakIntoProcessPlates() throws Exception {
        String body="[/Separation /Varnish /DeviceGray {1 exch sub}] setcolorspace "+
                ".75 setcolor true setoverprint 40 40 scale 3 2 true [3 0 0 -2 0 2] <a040> imagemask showpage";
        var ps=temp.resolve("spot.ps");
        var pdf=temp.resolve("spot.pdf");
        Files.writeString(ps,"%!PS\n"+body);
        Files.write(pdf,new PdfRenderer().render(new Interpreter(10000).render(body),new Viewport(0,0,40,40)));
        raster(ps,temp.resolve("source.tif"),"tiffsep");
        raster(pdf,temp.resolve("export.tif"),"tiffsep");
        for(String ink:java.util.List.of("Varnish","Cyan","Magenta","Yellow","Black")){
            String suffix="("+ink+").tif";
            var a=ImageIO.read(temp.resolve("source"+suffix).toFile()).getRaster();
            var b=ImageIO.read(temp.resolve("export"+suffix).toFile()).getRaster();
            int min=255,max=0;
            for(int y=0;y<40;y++)for(int x=0;x<40;x++){
                int sample=a.getSample(x,y,0);
                assertEquals(sample,b.getSample(x,y,0),ink);
                min=Math.min(min,sample);max=Math.max(max,sample);
            }
            if(ink.equals("Varnish"))assertTrue(max>min);
            else assertEquals(255,min,ink);
        }
    }
    @Test void nativeStencilChannels() throws Exception {
        compareChannels("1 0 0 0 setcmykcolor 40 40 scale 5 2 true [5 0 0 -2 0 2] <a850> imagemask showpage");
    }
    private void compareChannels(String body) throws Exception {
        var ps=temp.resolve("process.ps");
        Files.writeString(ps,"%!PS\n"+body);
        var pdf=temp.resolve("process.pdf");
        Files.write(pdf,new PdfRenderer().render(new Interpreter(10000).render(body),new Viewport(0,0,40,40)));
        var reference=temp.resolve("reference.pam");
        var candidate=temp.resolve("candidate.pam");
        raster(ps,reference,"pamcmyk32");
        raster(pdf,candidate,"pamcmyk32");
        assertTrue(Files.size(reference)>40*40*4);
        assertEquals(-1,Files.mismatch(reference,candidate));
    }
    @Test void vectorAndRasterOrientation() throws Exception {
        String body="1 1 1 setrgbcolor 0 0 40 40 rectfill 0 0 1 setrgbcolor 0 0 10 10 rectfill "
                +"gsave 10 20 translate 20 20 scale 2 2 8 [2 0 0 -2 0 2] <FF000000FF000000FFFFFF00> false 3 colorimage grestore "
                +"gsave 20 0 translate 20 10 scale 0 0 0 setrgbcolor 2 1 true [2 0 0 -1 0 1] <80> imagemask grestore "
                +"gsave 0 10 10 10 rectclip 1 0 0 setrgbcolor 0 10 20 10 rectfill grestore showpage";
        var ps=temp.resolve("reference.ps");Files.writeString(ps,"%!PS\n"+body);
        var pdf=temp.resolve("candidate.pdf");Files.write(pdf,new PdfRenderer().render(new Interpreter(10000).render(body),new Viewport(0,0,40,40)));
        var a=temp.resolve("a.png");var b=temp.resolve("b.png");raster(ps,a,"png16m");raster(pdf,b,"png16m");
        var reference=ImageIO.read(a.toFile());var candidate=ImageIO.read(b.toFile());
        int different=0;
        for(int y=0;y<40;y++)for(int x=0;x<40;x++)if(reference.getRGB(x,y)!=candidate.getRGB(x,y))different++;
        assertEquals(0,different,"nonmatching pixels");
    }
}
