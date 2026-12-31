package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.InkPlateRenderer;
import io.github.carstenartur.postscript.render.PdfRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OutputExtensionsTest {
    private final Interpreter i=new Interpreter(100000,new PortableTrueType());
    private static final String MASK="<< /ImageType 4 /Width 2 /Height 1 /BitsPerComponent 4 /ImageMatrix [2 0 0 -1 0 1] /Decode [1 0] /MaskColor [0 3] /DataSource <3f> >> image";
    @Test void maskBeforeDecode(){
        var r=i.render(MASK).drawings().getFirst().raster();
        assertEquals(RasterImage.Format.RGBA8,r.format());
        assertEquals(0,r.sample(0,0,3));assertEquals(255,r.sample(1,0,3));
        assertEquals(0,r.rgb(1,0));
        assertThrows(IllegalArgumentException.class,()->i.render(MASK.replace("[0 3]","[3 2]")));
        assertThrows(IllegalArgumentException.class,()->i.render(MASK.replace("[0 3]","[16]")));
        var rgb=i.render("/DeviceRGB setcolorspace "+MASK.replace("[0 3]","[3 4 5]").replace("[1 0]","[0 1 0 1 0 1]")
                .replace("<3f>","[<33> <44> <5f>] /MultipleDataSources true")).drawings().getFirst().raster();
        assertEquals(0,rgb.sample(0,0,3));assertEquals(255,rgb.sample(1,0,3));
        assertEquals(0x3344ff,rgb.rgb(1,0));
    }
    @Test void plateKnockoutAndScreen(){
        var view=new Viewport(0,0,4,2);
        var cyan=new InkPlateRenderer("Cyan",1,100);
        var spot=new InkPlateRenderer("Varnish",1,100);
        String base="1 0 0 0 setcmykcolor 0 0 4 2 rectfill ";
        String overlay="[/Separation /Varnish /DeviceGray {1 exch sub}] setcolorspace 1 setcolor 0 0 2 2 rectfill";
        var knockout=i.render(base+overlay);
        assertEquals(255,cyan.render(knockout,view).getRGB(0,0)&255);
        assertEquals(0,spot.render(knockout,view).getRGB(0,0)&255);
        assertEquals(255,spot.render(knockout,view).getRGB(3,0)&255);
        assertEquals(0,cyan.render(i.render(base+"true setoverprint "+overlay),view).getRGB(0,0)&255);
        var screened=cyan.render(i.render("<< /HalftoneType 3 /Width 2 /Height 1 /Thresholds <40c0> >> sethalftone .5 0 0 0 setcmykcolor 0 0 4 2 rectfill"),view);
        assertEquals(0,screened.getRGB(0,0)&255);assertEquals(255,screened.getRGB(1,0)&255);
        assertThrows(IllegalArgumentException.class,()->cyan.render(i.render("0 0 2 2 rectfill"),view));
    }
    @Test void platesUseNamedThresholdsWhileCompositePdfUsesTheFallback(){
        var view=new Viewport(0,0,4,2);
        var page=i.render("""
                << /HalftoneType 5
                   /Default << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <c0> >>
                   /Cyan << /HalftoneType 3 /Width 1 /Height 1 /Thresholds <40> >>
                >> sethalftone .5 .5 0 0 setcmykcolor 0 0 4 2 rectfill
                """);
        assertEquals(0,new InkPlateRenderer("Cyan",1,100).render(page,view).getRGB(1,1)&255);
        assertEquals(255,new InkPlateRenderer("Magenta",1,100).render(page,view).getRGB(1,1)&255);
        String pdf=new String(new PdfRenderer().render(page,view),StandardCharsets.ISO_8859_1);
        assertFalse(pdf.contains("/HalftoneType 5"));
        assertEquals(1,pdf.split("/HalftoneType 6",-1).length-1);
        assertTrue(pdf.contains("stream\n\u00c0\nendstream"));
        assertTrue(pdf.contains("0.5 0.5 0 0 k"));
    }
    @Test void invalidCallbackPreservesPreviousScreen(){
        var vm=i.withLanguageLevel(LanguageLevel.LEVEL_3);
        assertEquals(List.of(19d),vm.executeObjects("""
                60 19 {pop} setscreen
                { 60 13 {pop pop -2} setscreen } stopped pop clear
                currentscreen pop exch pop
                """));
    }
    @Test void mixedScreensKeepPriorMarksOutsideCoverage(){
        var plate=new InkPlateRenderer("Cyan",1,100);
        var page=i.render("<< /HalftoneType 3 /Width 1 /Height 1 /Thresholds <40> >> sethalftone "+
                ".5 0 0 0 setcmykcolor 0 0 4 2 rectfill "+
                "<< /HalftoneType 3 /Width 1 /Height 1 /Thresholds <c0> >> sethalftone 0 0 2 2 rectfill");
        var output=plate.render(page,new Viewport(0,0,4,2));
        assertEquals(255,output.getRGB(0,0)&255);
        assertEquals(0,output.getRGB(3,0)&255);
    }
    @Test void duplex(){
        String device="<< /Duplex true /Tumble true >> setpagedevice ";
        assertEquals(List.of(true,true),i.executeObjects(device+"currentpagedevice dup /Duplex get exch /Tumble get"));
        var viewport=new Viewport(0,0,20,20);
        var page=i.render(device+"1 2 3 4 rectfill");
        String pdf=new String(new PdfRenderer().render(page,viewport),StandardCharsets.ISO_8859_1);
        assertTrue(pdf.contains("/Duplex /DuplexFlipShortEdge"));
        assertThrows(IllegalArgumentException.class,()->new PdfRenderer().renderPages(List.of(page,i.render("0 0 1 1 rectfill")),viewport));
        assertThrows(IllegalArgumentException.class,()->i.executeObjects("<< /Duplex 1 >> setpagedevice"));
    }
    @Test void sharedIntervals(){
        for(int mode=1;mode<=4;mode++){
            var files=new VirtualFileSystem(Map.of(),Set.of("%stdout"),10000);
            var job=new Interpreter(10000,new PortableTrueType(),10000,10000,10000,null,null,files);
            job.executeObjects(mode+" setobjectformat /s (abcdefSECRETgh) def [s 2 4 getinterval s 0 4 getinterval s 12 2 getinterval] 0 printobject");
            String data=new String(files.output("%stdout"),StandardCharsets.ISO_8859_1);
            assertFalse(data.contains("SECRET"));
            assertEquals(List.of(90d,103d),i.execute(data+" dup 0 get 0 90 put dup 1 get 2 get exch 2 get 0 get"));
        }
    }
}
