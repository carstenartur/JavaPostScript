package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.Java2DClipPathResolver;
import io.github.carstenartur.postscript.render.Java2DDctDecoder;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import io.github.carstenartur.postscript.render.PdfRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ExtendedDifferentialIT {
    @TempDir Path temp;
    private final Interpreter i=new Interpreter(100000,new Java2DFontMetrics(),100000,1000,1000,new Java2DDctDecoder(),null,null,new Java2DClipPathResolver());
    private String evaluate(String source) throws Exception {
        Path result=Files.createTempFile(temp,"eval",".txt"),log=Files.createTempFile(temp,"eval",".log");
        var process=new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),"-q","-dSAFER","-dNODISPLAY","-dBATCH","-dNOPAUSE","-").redirectOutput(result.toFile()).redirectError(log.toFile()).start();
        try(var stdin=process.getOutputStream()){stdin.write((source+"\nquit\n").getBytes(StandardCharsets.US_ASCII));}
        if(!process.waitFor(30,TimeUnit.SECONDS)){process.destroyForcibly();fail("Ghostscript timeout");}
        assertEquals(0,process.exitValue(),Files.readString(log)+Files.readString(result));
        return Files.readString(result).strip();
    }
    @Test void fourComponentDct() throws Exception {
        for(String fixture:new String[]{FourComponentJpegTest.CMYK,FourComponentJpegTest.YCCK}){
            String ps="<"+HexFormat.of().formatHex(Base64.getDecoder().decode(fixture))+"> /DCTDecode filter 256 string readstring pop";
            String[] reference=evaluate(ps+" { = } forall").split("\\s+");
            byte[] actual=i.executeStreaming(ps).getFirst().toString().getBytes(StandardCharsets.ISO_8859_1);
            assertEquals(actual.length,reference.length);
            for(int j=0;j<actual.length;j++)assertEquals(Integer.parseInt(reference[j]),actual[j]&255,1);
        }
    }
    @Test void compositeAndType42Widths() throws Exception {
        String[] cases={CompositeAndType42Test.composite(2)+"<00410142> stringwidth",CompositeAndType42Test.composite(4)+"<41C2> stringwidth",CompositeAndType42Test.composite(5)+"<004100C2> stringwidth",CompositeAndType42Test.type42()+"(AA) stringwidth",CompositeAndType42Test.verticalFont()+"(AA) stringwidth"};
        for(String ps:cases){
            String[] reference=evaluate(ps+" exch = =").split("\\s+");var width=i.execute(ps);
            assertEquals(Double.parseDouble(reference[0]),width.getFirst(),.1);assertEquals(Double.parseDouble(reference[1]),width.getLast(),.01);
        }
    }
    private void raster(Path source,Path output) throws Exception {
        var log=temp.resolve(output.getFileName()+".log");
        var process=new ProcessBuilder(System.getProperty("ghostscript.executable","gs"),"-q","-dSAFER","-dBATCH","-dNOPAUSE","-sDEVICE=png16m","-r72","-g40x40","-dFIXEDMEDIA","-dGraphicsAlphaBits=1","-dTextAlphaBits=1","-sOutputFile="+output,source.toString())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if(!process.waitFor(30,TimeUnit.SECONDS)){process.destroyForcibly();fail("Ghostscript timeout");}
        assertEquals(0,process.exitValue(),Files.readString(log));
    }
    private double compare(String body,String name) throws Exception {
        var ps=temp.resolve(name+".ps");Files.writeString(ps,"%!PS\n"+body+" showpage");
        var pdf=temp.resolve(name+".pdf");Files.write(pdf,new PdfRenderer().render(i.render(body),new Viewport(0,0,40,40)));
        var a=temp.resolve(name+"-ps.png");var b=temp.resolve(name+"-pdf.png");raster(ps,a);raster(pdf,b);
        var reference=ImageIO.read(a.toFile());var candidate=ImageIO.read(b.toFile());long error=0;
        for(int y=0;y<40;y++)for(int x=0;x<40;x++)for(int shift=0;shift<=16;shift+=8)
            error+=Math.abs(((reference.getRGB(x,y)>>shift)&255)-((candidate.getRGB(x,y)>>shift)&255));
        double mae=error/(40.0*40*3*255);System.out.println(name+" normalized RGB MAE "+mae);return mae;
    }
    @Test void patternsAndShadings() throws Exception {
        String pattern="/p << /PatternType 1 /PaintType 1 /TilingType 1 /BBox [0 0 4 4] /XStep 4 /YStep 4 /PaintProc {pop 1 0 0 setrgbcolor 0 0 2 4 rectfill} >> matrix makepattern def /Pattern setcolorspace p setpattern 0 0 40 40 rectfill";
        assertEquals(0,compare(pattern,"colored-pattern"));
        String function="/Function << /FunctionType 2 /Domain [0 1] /C0 [0] /C1 [1] /N 1 >>";
        assertEquals(0,compare("<< /ShadingType 2 /Coords [0 0 40 0] /ColorSpace /DeviceGray /BBox [0 0 40 40] "+function+" >> shfill","axial"));
        assertTrue(compare("<< /ShadingType 3 /Coords [20 20 0 20 20 20] /ColorSpace /DeviceGray /BBox [0 0 40 40] "+function+" >> shfill","radial")<.045);
        assertTrue(compare("<< /ShadingType 3 /Coords [8 20 5 32 20 10] /ColorSpace /DeviceGray /BBox [0 0 40 40] "+function+" >> shfill","non-nested-radial")<.025);
        String stitching="/Function << /FunctionType 3 /Domain [0 1] /Functions [<< /FunctionType 2 /Domain [0 1] /C0 [0] /C1 [1] /N 1 >> << /FunctionType 2 /Domain [0 1] /C0 [1] /C1 [0] /N 1 >>] /Bounds [.5] /Encode [0 1 0 1] >>";
        assertTrue(compare("<< /ShadingType 2 /Coords [0 0 40 0] /ColorSpace /DeviceGray /BBox [0 0 40 40] "+stitching+" >> shfill","stitching")<.025);
        String sampled="/Function << /FunctionType 0 /Domain [0 1] /Range [0 1] /Size [3] /BitsPerSample 8 /DataSource <00FF00> >>";
        assertTrue(compare("<< /ShadingType 2 /Coords [0 0 40 0] /ColorSpace /DeviceGray /BBox [0 0 40 40] "+sampled+" >> shfill","sampled")<.025);
        String grid="<< /ShadingType 1 /ColorSpace /DeviceGray /Domain [0 1 0 1] /Matrix [40 0 0 40 0 0] /Function << /FunctionType 0 /Domain [0 1 0 1] /Range [0 1] /Size [2 2] /BitsPerSample 8 /DataSource <004080FF> >> >> shfill";
        assertTrue(compare(grid,"function-grid")<.025);
        String channels="<< /ShadingType 2 /Coords [0 0 40 0] /ColorSpace /DeviceRGB /BBox [0 0 40 40] /Function [<< /FunctionType 2 /Domain [0 1] /C0 [0] /C1 [1] /N 1 >> << /FunctionType 2 /Domain [0 1] /C0 [1] /C1 [0] /N 1 >> << /FunctionType 2 /Domain [0 1] /C0 [0.5] /C1 [0.5] /N 1 >>] >> shfill";
        assertTrue(compare(channels,"function-channels")<.025);
        String triangle="<< /ShadingType 4 /ColorSpace /DeviceRGB /DataSource [0 0 0 1 0 0 0 40 0 0 1 0 0 0 40 0 0 1] >> shfill";
        assertTrue(compare(triangle,"mesh-triangle")<.025);
        String lattice="<< /ShadingType 5 /ColorSpace /DeviceGray /VerticesPerRow 2 /DataSource [0 0 0 40 0 .25 0 40 .75 40 40 1] >> shfill";
        assertTrue(compare(lattice,"mesh-lattice")<.025);
        String binary="<< /ShadingType 4 /ColorSpace /DeviceGray /BitsPerCoordinate 8 /BitsPerComponent 8 /BitsPerFlag 8 /Decode [0 40 0 40 0 1] /DataSource <0000000000FF00400000FFFF> >> shfill";
        assertTrue(compare(binary,"mesh-binary")<.025);
        String calculator="<< /ShadingType 1 /ColorSpace /DeviceGray /Domain [0 1 0 1] /Matrix [40 0 0 40 0 0] /Function << /FunctionType 4 /Domain [0 1 0 1] /Range [0 1] /Function {add .5 mul dup .5 gt {dup mul} if} >> >> shfill";
        assertTrue(compare(calculator,"calculator")<.025);
        assertTrue(compare(pattern.replace("0 0 40 40 rectfill","2 setlinewidth 0 10 moveto 40 10 lineto stroke"),"pattern-stroke")<.01);
        assertTrue(compare(pattern.replace("0 0 40 40 rectfill","40 40 scale 2 1 true [2 0 0 -1 0 1] <80> imagemask"),"pattern-mask")<.005);
    }
}
