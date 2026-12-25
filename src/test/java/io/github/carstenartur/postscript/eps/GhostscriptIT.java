package io.github.carstenartur.postscript.eps;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GhostscriptIT {
    @Test void compareCorpus() throws Exception {
        Path dir=Path.of("target/corpus");
        var rows=new ArrayList<String>();
        rows.add("file\tstatus\tmean_absolute_rgb_error\tdifferent_pixels");
        int count=0;
        boolean matplotlibCompared=false,gnuplotCompared=false,graphvizCompared=false,inkscapeCompared=false,dvipsCompared=false;
        try(var stream=Files.list(dir)) {
            for(Path eps:stream.filter(p->p.toString().endsWith(".eps")).sorted().toList()) {
                count++;
                Path reference=dir.resolve(eps.getFileName()+".gs.png");
                Path log=dir.resolve(eps.getFileName()+".gs.log");
                var process=new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),
                    "-dSAFER","-dBATCH","-dNOPAUSE","-dEPSCrop","-sDEVICE=png16m",
                    "-r72","-dGraphicsAlphaBits=4","-dTextAlphaBits=4",
                    "-sOutputFile="+reference.toAbsolutePath(),eps.toAbsolutePath().toString())
                    .redirectErrorStream(true).redirectOutput(log.toFile()).start();
                if(!process.waitFor(30,TimeUnit.SECONDS)) {
                    process.destroyForcibly(); fail("Ghostscript timeout: "+eps);
                }
                assertEquals(0,process.exitValue(),"Ghostscript failed: "+log);
                Path actual=dir.resolve(eps.getFileName()+".png");
                if(!Files.exists(actual)) {
                    rows.add(eps.getFileName()+"\tUNSUPPORTED\tNA\tNA"); continue;
                }
                BufferedImage a=ImageIO.read(actual.toFile()),b=ImageIO.read(reference.toFile());
                assertNotNull(a);assertNotNull(b);
                if(a.getWidth()!=b.getWidth()||a.getHeight()!=b.getHeight()) {
                    rows.add(eps.getFileName()+"\tSIZE_MISMATCH\tNA\tNA");continue;
                }
                long error=0,different=0;
                for(int y=0;y<a.getHeight();y++) for(int x=0;x<a.getWidth();x++) {
                    int av=white(a.getRGB(x,y)),bv=white(b.getRGB(x,y));
                    if(av!=bv) different++;
                    for(int shift=0;shift<=16;shift+=8) error+=Math.abs(((av>>shift)&255)-((bv>>shift)&255));
                }
                long pixels=(long)a.getWidth()*a.getHeight();
                if(eps.getFileName().toString().equals("matplotlib-lines.eps")) {
                    matplotlibCompared=true;
                    assertTrue(error/(3.0*pixels*255)<=0.01,"Matplotlib RGB error regression");
                }
                if(eps.getFileName().toString().equals("dvips-typesetting.eps")) {
                    dvipsCompared=true;
                    assertTrue(error/(3.0*pixels*255)<=0.02,"dvips RGB error regression");
                }
                if(eps.getFileName().toString().equals("inkscape-shapes.eps")) {
                    inkscapeCompared=true;
                    assertTrue(error/(3.0*pixels*255)<=0.01,"Inkscape RGB error regression");
                }
                if(eps.getFileName().toString().equals("graphviz-graph.eps")) {
                    graphvizCompared=true;
                    assertTrue(error/(3.0*pixels*255)<=0.025,"Graphviz RGB error regression");
                }
                if(eps.getFileName().toString().equals("gnuplot-lines.eps")) {
                    gnuplotCompared=true;
                    assertTrue(error/(3.0*pixels*255)<=0.015,"Gnuplot RGB error regression");
                }
                rows.add(String.format(Locale.ROOT,"%s\tCOMPARED\t%.6f\t%d",eps.getFileName(),error/(3.0*pixels*255),different));
            }
        }
        Files.write(dir.resolve("ghostscript-results.tsv"),rows);
        rows.forEach(System.out::println);
        if(Boolean.getBoolean("corpus.dvips.required")) assertTrue(dvipsCompared,"dvips reference comparison required");
        if(Boolean.getBoolean("corpus.inkscape.required")) assertTrue(inkscapeCompared,"Inkscape reference comparison required");
        assertTrue(count>=3);
        assertTrue(matplotlibCompared,"Matplotlib reference comparison required");
        assertTrue(graphvizCompared,"Graphviz reference comparison required");
        assertTrue(gnuplotCompared,"Gnuplot reference comparison required");
    }
    private static int white(int argb) {
        int alpha=argb>>>24,result=0;
        for(int shift=0;shift<=16;shift+=8) {
            int channel=(argb>>shift)&255;
            result|=((channel*alpha+255*(255-alpha)+127)/255)<<shift;
        }
        return result;
    }
}
