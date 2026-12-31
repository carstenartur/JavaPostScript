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
import java.util.List;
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
    // PLRM 3rd ed., §§3.2.2, 3.9, 3.11, 3.13 and §8.2 (pathbbox).
    // Each synthetic program must leave exactly one true result. Checking the
    // stack size also catches lost operands and extra values from callbacks.
    private void comparePredicates(String... programs) throws Exception {
        for(String ps:programs){
            assertEquals(List.of("true","0"),evaluate(ps+" = count =").lines().toList(),ps);
            assertEquals(List.of(true),i.executeObjects(ps),ps);
            assertEquals(List.of(true),i.executeStreaming(ps),ps);
        }
    }

    @Test void implicitResources() throws Exception {
        comparePredicates(
                "7 /ShadingType findresource 7 eq",
                "/DeviceN /ColorSpaceFamily findresource /DeviceN eq",
                "/NullEncode /Filter resourcestatus {0 eq exch 0 eq and} {false} ifelse",
                "(ASCIIHexDecode) /Filter findresource /ASCIIHexDecode eq",
                "false (ASCIIHex*) { type /stringtype eq or } 32 string /Filter resourceforall",
                "false (*) { 3 eq or } 0 string /ImageType resourceforall",
                "/StandardEncoding /Encoding findresource StandardEncoding eq");
    }

    @Test void numericAndSyntaxErrors() throws Exception {
        comparePredicates(
                "(1e+) token pop type /nametype eq exch pop",
                "(16#ff rest) token pop 255 eq exch (rest) eq and",
                "{ (<abZ>) token } stopped { clear $error /errorname get /syntaxerror eq } if",
                "{ (<~!~>) token } stopped { clear $error /errorname get /syntaxerror eq } if",
                "true 1 .5 2 {type /realtype eq and} for");
    }

    @Test void standardErrorHandlers() throws Exception {
        comparePredicates(
                "true [/typecheck /undefinedresult /invalidaccess /syntaxerror /undefinedresource] " +
                        "{errordict exch get xcheck and} forall",
                "true setglobal {7 (bad) add} stopped { clear currentglobal not $error /errorname get " +
                        "/typecheck eq and } if",
                "/saved errordict /undefinedresult get def errordict /undefinedresult { /seen true def saved " +
                        "} put {3 0 div} stopped { clear seen $error /errorname get /undefinedresult eq and } if",
                "{-1 {} repeat} stopped { clear $error /errorname get /rangecheck eq } if");
    }

    @Test void devicePathBounds() throws Exception {
        comparePredicates(
                "[1 0 1 1 0 0] concat 0 0 moveto 3 8 lineto pathbbox " +
                        "8 eq exch 11 eq and exch 0 eq and exch -8 eq and",
                "1 2 moveto 3 8 lineto 1000 500 moveto pathbbox " +
                        "8 eq exch 3 eq and exch 2 eq and exch 1 eq and",
                "4 5 moveto pathbbox 4 array astore true exch {type /realtype eq and} forall");
    }

    @Test void outputFilterPackets() throws Exception {
        comparePredicates(
                "/s 9 string def /f s /ASCIIHexEncode filter def f (ABCD) writestring f closefile s " +
                        "(41424344>) eq",
                "/s 12 string def /f s /ASCII85Encode filter def f <00000000FFFFFFFF000000> writestring f " +
                        "closefile s (zs8W-!!!!!~>) eq",
                "/s 5 string def /f s 3 /RunLengthEncode filter def f (AAAAAA) writestring f closefile s " +
                        "<FE41FE4180> eq",
                "/s 3 string def /f s /NullEncode filter def f (xyz) writestring f closefile s (xyz) eq",
                "/parts [(4) (14) (2>FF) (43)] def /pos 0 def /f { parts pos get /pos pos 1 add def } " +
                        "/ASCIIHexDecode filter def f 9 string readstring pop (AB) eq pos 3 eq and");
    }

    @Test void stringOrderingAndReusableInput() throws Exception {
        for(String ps:new String[]{"<80> <7f> gt","(ab) (abc) lt","(a) (a) ge","() () le",
                "(4142>) << /Filter /ASCIIHexDecode >> /ReusableStreamDecode filter read pop 65 eq"}){
            assertEquals(evaluate(ps+" ="),i.executeObjects(ps).getFirst().toString(),ps);
        }
    }
    @Test void referenceEqualityAndAccess() throws Exception {
        for(String ps:new String[]{"(a) /a eq","/add /add cvx eq","(a) /b ne","[] [] eq","[1] [1] ne",
                "/a [1 2 3] def a 0 2 getinterval a 0 2 getinterval eq",
                "/a [1 1] def a 0 1 getinterval a 1 1 getinterval ne",
                "{ << >> noaccess setpagedevice } stopped"}){
            String expected=evaluate(ps+" =");
            assertEquals(expected,i.executeObjects(ps).getLast().toString(),ps);
            assertEquals(expected,i.executeStreaming(ps).getLast().toString(),ps);
        }
    }

    @Test void alignedMask() throws Exception {
        assertEquals(0,compare(AlignedImageTest.PS,"explicit-mask"),0.0);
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
        String[] cases={CompositeAndType42Test.composite(2)+"<00410142> stringwidth",CompositeAndType42Test.composite(4)+"<41C2> stringwidth",CompositeAndType42Test.composite(5)+"<004100C2> stringwidth",CompositeAndType42Test.stateful(3)+"<41FF014142FF0043> stringwidth",CompositeAndType42Test.stateful(8)+"<410E41420F43> stringwidth",CompositeAndType42Test.type42()+"(AA) stringwidth",CompositeAndType42Test.verticalFont()+"(AA) stringwidth"};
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
    @Test void maskedImage() throws Exception {
        String ps="1 0 0 setrgbcolor 0 0 40 40 rectfill /DeviceGray setcolorspace 40 40 scale "+
                "<< /ImageType 4 /Width 2 /Height 1 /BitsPerComponent 8 /ImageMatrix [2 0 0 -1 0 1] "+
                "/Decode [1 0] /MaskColor [0 40] /DataSource <20ff> >> image";
        assertTrue(compare(ps,"image-type4")<.001);
    }
    @Test void configuredIccProfile() throws Exception {
        // The integration environment may supply a licensed local CMYK profile;
        // never bundle a system profile into this repository.
        String profile=System.getProperty("postscript.testCmykProfile");
        if(profile==null)return;
        var source=java.awt.color.ICC_Profile.getInstance(profile);
        var transform=new io.github.carstenartur.postscript.render.Java2DCmykColorTransform(source);
        var interpreter=new Interpreter(100000,new Java2DFontMetrics(),100000,1000,1000,new Java2DDctDecoder(),transform,null,new Java2DClipPathResolver());
        String ps="<< /ShadingType 2 /ColorSpace /DeviceCMYK /Coords [0 0 40 0] /Function << /FunctionType 2 /Domain [0 1] /C0 [0 0 0 0] /C1 [1 0 0 0] /N 1 >> >> shfill";
        var page=interpreter.render(ps);var bytes=new PdfRenderer().render(page,new Viewport(0,0,40,40));
        String pdf=new String(bytes,StandardCharsets.ISO_8859_1);
        assertTrue(pdf.contains("/ICCBased"));assertTrue(pdf.contains("/N 4 /Alternate /DeviceCMYK"));
        var image=page.drawings().getFirst().shading().raster(0,0,40,40,40,40,1600);
        var expected=transform.toRgb(.5125,0,0,0);
        assertEquals(Math.round(expected.red()*255),image.sample(20,20,0),1);
        assertEquals(Math.round(expected.green()*255),image.sample(20,20,1),1);
        assertEquals(Math.round(expected.blue()*255),image.sample(20,20,2),1);
        Path file=temp.resolve("profile.pdf");Files.write(file,bytes);raster(file,temp.resolve("profile.png"));
        System.out.println("Configured CMYK ICC profile embedded and rendered by Ghostscript");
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
        String boundary="0 0 0 13 0 27 0 40 13 40 27 40 40 40 40 27 40 13 40 0 27 0 13 0 ";
        String colors="0 .25 1 .75";
        String coons="<< /ShadingType 6 /ColorSpace /DeviceGray /DataSource [0 "+boundary+colors+"] >> shfill";
        assertTrue(compare(coons,"patch-coons")<.025);
        String tensor="<< /ShadingType 7 /ColorSpace /DeviceGray /DataSource [0 "+boundary+"13 13 13 27 27 27 27 13 "+colors+"] >> shfill";
        assertTrue(compare(tensor,"patch-tensor")<.025);
        String curved="<< /ShadingType 6 /ColorSpace /DeviceGray /DataSource [0 5 5 0 15 0 25 5 35 15 40 25 40 35 35 40 25 40 15 35 5 25 0 15 0 0 .25 1 .75] >> shfill";
        assertTrue(compare(curved,"patch-curved")<.025);
        String joined="<< /ShadingType 6 /ColorSpace /DeviceGray /DataSource [0 0 0 0 7 0 13 0 20 7 20 13 20 20 20 20 13 20 7 20 0 13 0 7 0 0 .25 1 .75 1 20 27 20 33 20 40 13 40 7 40 0 40 0 33 0 27 .8 .2] >> shfill";
        assertTrue(compare(joined,"patch-shared-edge")<.025);
        String patchBinary="<< /ShadingType 6 /ColorSpace /DeviceGray /BitsPerCoordinate 8 /BitsPerComponent 8 /BitsPerFlag 8 /Decode [0 40 0 40 0 1] /DataSource <000000005500AA00FF55FFAAFFFFFFFFAAFF55FF00AA0055000040FFBF> >> shfill";
        assertTrue(compare(patchBinary,"patch-binary")<.025);
        String cmyk="<< /ShadingType 3 /ColorSpace /DeviceCMYK /Coords [8 20 5 32 20 10] /Function << /FunctionType 2 /Domain [0 1] /C0 [0 0 0 0] /C1 [1 0 0 0] /N 1 >> >> shfill";
        assertTrue(compare(cmyk,"cmyk-non-nested")<.025);
        String calculator="<< /ShadingType 1 /ColorSpace /DeviceGray /Domain [0 1 0 1] /Matrix [40 0 0 40 0 0] /Function << /FunctionType 4 /Domain [0 1 0 1] /Range [0 1] /Function {add .5 mul dup .5 gt {dup mul} if} >> >> shfill";
        assertTrue(compare(calculator,"calculator")<.025);
        assertTrue(compare(pattern.replace("0 0 40 40 rectfill","2 setlinewidth 0 10 moveto 40 10 lineto stroke"),"pattern-stroke")<.01);
        assertTrue(compare(pattern.replace("0 0 40 40 rectfill","40 40 scale 2 1 true [2 0 0 -1 0 1] <80> imagemask"),"pattern-mask")<.005);
    }
}
