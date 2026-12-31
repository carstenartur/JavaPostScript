package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.render.InkPlateRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProcessTrappingTest {
    private static final String BEGIN="/Trapping /ProcSet findresource begin ";
    private static final String ENABLE="<< /Enabled true /TrapWidth 2 >> settrapparams ";
    private static final String ZONE="0 0 moveto 12 0 lineto 12 8 lineto 0 8 lineto closepath settrapzone ";
    private static final String PAINT="1 0 0 0 setcmykcolor 0 0 6 8 rectfill 0 1 0 0 setcmykcolor 6 0 6 8 rectfill ";
    private final Interpreter vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.LEVEL_3);
    private static final Viewport VIEW=new Viewport(0,0,12,8);

    private static int sample(GraphicsModel.Page page,String name,int x,int y){
        return new InkPlateRenderer(name,1,1000).render(page,VIEW).getRGB(x,y)&255;
    }

    @Test void lighterInkSpreadsOnlyAcrossTheSelectedWidth(){
        var page=vm.render(BEGIN+ENABLE+ZONE+"end "+PAINT);
        assertEquals(0,sample(page,"Cyan",7,3));
        assertEquals(255,sample(page,"Cyan",8,3));
        assertEquals(255,sample(page,"Magenta",5,3));
        assertEquals(255,sample(vm.render(PAINT),"Cyan",6,3));
    }

    @Test void overlappingDisabledZoneWinsOnlyWithinItsOwnPath(){
        var page=vm.renderStreaming(BEGIN+ENABLE+ZONE+
                "<< /Enabled false >> settrapparams 0 0 moveto 12 0 lineto 12 4 lineto 0 4 lineto closepath settrapzone end "+PAINT);
        assertEquals(2,page.trapZones().size());
        assertThrows(UnsupportedOperationException.class,()->page.trapZones().getFirst().path().clear());
        assertEquals(0,sample(page,"Cyan",6,1));
        assertEquals(255,sample(page,"Cyan",6,6));
    }

    @Test void snapshotsOutliveVmAndGraphicsRestorationButNotPrinting(){
        var pages=vm.renderPages(BEGIN+"save gsave "+ENABLE+
                "<< /ColorantZoneDetails << /Cyan << /TrapColorScaling .5 >> >> >> settrapparams "+
                ZONE+"grestore restore end "+PAINT+"showpage "+PAINT+"showpage");
        assertEquals(2,pages.size());
        assertEquals(.5,pages.getFirst().trapZones().getFirst().channel("Cyan").scaling());
        assertEquals(127,sample(pages.getFirst(),"Cyan",6,1));
        assertTrue(pages.getLast().trapZones().isEmpty());
    }

    @Test void installDefaultsReturnBeforeBeginPage(){
        var pages=vm.renderPages("<< /Install {"+BEGIN+ENABLE+ZONE+"end} >> setpagedevice "+
                BEGIN+"<< /Enabled false >> settrapparams "+ZONE+"end "+PAINT+"showpage "+PAINT+"showpage");
        assertEquals(2,pages.getFirst().trapZones().size());
        assertEquals(1,pages.getLast().trapZones().size());
        assertEquals(0,sample(pages.getLast(),"Cyan",6,3));
    }

    @Test void smallOpposingStepsAndColorToPaperDoNotSpread(){
        String colors="1 0 0 0 setcmykcolor 0 0 6 8 rectfill .99 1 0 0 setcmykcolor 6 0 6 8 rectfill";
        assertEquals(sample(vm.render(colors),"Cyan",6,3),sample(vm.render(BEGIN+ENABLE+ZONE+"end "+colors),"Cyan",6,3));
        var page=vm.render(BEGIN+ENABLE+ZONE+"end 1 0 0 0 setcmykcolor 0 0 6 8 rectfill");
        assertEquals(255,sample(page,"Cyan",6,3));
    }

    @Test void blackRuleUsesSeparateWidthAndDoesNotReverse(){
        var page=vm.render(BEGIN+ENABLE+"<< /BlackWidth 1.5 >> settrapparams "+ZONE+"end "+
                "0 0 1 0 setcmykcolor 0 0 6 8 rectfill 0 0 0 1 setcmykcolor 6 0 6 8 rectfill");
        assertEquals(0,sample(page,"Yellow",8,3));
        assertEquals(255,sample(page,"Yellow",9,3));
        assertEquals(255,sample(page,"Black",5,3));
    }

    @Test void horizontalEdgesRespectThePlateScale(){
        var page=vm.render(BEGIN+ENABLE+ZONE+"end "+
                "1 0 0 0 setcmykcolor 0 0 12 4 rectfill 0 1 0 0 setcmykcolor 0 4 12 4 rectfill");
        var plate=new InkPlateRenderer("Cyan",2,1000).render(page,VIEW);
        assertEquals(0,plate.getRGB(10,4)&255);
        assertEquals(255,plate.getRGB(10,3)&255);
    }

    @Test void overprintAndKnockoutPrecedeTrapping(){
        var plain=new Interpreter(10000);
        String marks="1 0 0 0 setcmykcolor 0 0 12 8 rectfill 0 1 0 0 setcmykcolor 6 0 6 8 rectfill";
        assertEquals(255,sample(plain.render("true setoverprint "+marks),"Cyan",9,2));
        assertEquals(255,sample(plain.render("true setoverprintmode false setoverprint "+marks),"Cyan",9,2));
        assertEquals(0,sample(plain.render(BEGIN+ENABLE+ZONE+"end true setoverprintmode true setoverprint "+marks),"Cyan",9,2));
    }

    @Test void compatibilityModeDistinguishesZeroVectorTintFromImageSamples(){
        var compatibility=new Interpreter(10000);
        String mode="true setoverprint true setoverprintmode ";
        var page=compatibility.render(mode+PAINT.replace("6 0 6 8 rectfill","0 0 12 8 rectfill"));
        var ink=page.drawings().getLast().ink();
        assertEquals(-1d,ink.plateCoverage("Cyan",false));
        assertEquals(0d,ink.plateCoverage("Cyan",true));
        assertEquals(0,sample(page,"Cyan",2,3));
        assertEquals(List.of(true,true),compatibility.executeObjects(mode+
                "gsave false setoverprintmode grestore currentoverprintmode currentoverprint"));
        assertEquals(List.of(false,false),vm.executeObjects(
                "systemdict /setoverprintmode known systemdict /currentoverprintmode known"));
        assertThrows(IllegalArgumentException.class,()->compatibility.executeObjects("1 setoverprintmode"));
    }
}
