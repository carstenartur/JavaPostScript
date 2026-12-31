package io.github.carstenartur.postscript;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PageDeviceSettingsTest {
    private final Interpreter vm=new Interpreter(100000).withLanguageLevel(LanguageLevel.LEVEL_3);

    @Test void devicePixelsAndPointsUseDifferentScales(){
        var raster=new Interpreter(100000,new PortableTrueType(),100000,1000,1000,null,null,null,
                new PortablePathResolver(),Interpreter.MaskSampling.HONOR_HINT,
                new Interpreter.RasterDevice(0,0,2,200,200)).withLanguageLevel(LanguageLevel.LEVEL_3);
        assertEquals(List.of(144d,144d,10d,210d),raster.execute("""
            << /PageOffset [2 3] /Margins [6 4] /HWResolution [144 144] >> setpagedevice
            currentpagedevice /HWResolution get aload pop 0 0 transform
            """));
    }

    @Test void failedResolutionDoesNotDeactivateTheDevice(){
        assertEquals(List.of(0d,1d),vm.execute("""
            /calls 0 def
            << /Margins [1 2] /EndPage {pop pop /calls calls 1 add def false} >> setpagedevice
            { << /Margins [7 9] /HWResolution [300 300] >> setpagedevice } stopped
            { clear calls currentpagedevice /Margins get 0 get } if
            """));
    }

    @Test void metadataSurvivesInstallationAndCannotBeChangedByAliases(){
        assertEquals(List.of(10d,20d),vm.execute("""
            /b [10 20 80 90] def
            << /ImagingBBox b /Install {2 2 scale} >> setpagedevice
            b 0 1 put currentpagedevice /ImagingBBox get 1 1 put
            currentpagedevice /ImagingBBox get dup 0 get exch 1 get
            """));
    }

    @Test void copyCountFollowsDictionaryStackAtAllLevels(){
        for(int level=1;level<=3;level++){
            var profile=vm.withLanguageLevel(LanguageLevel.of(level));
            String source="1 dict begin /#copies 2 def showpage end showpage";
            var pages=profile.renderPages(source);
            assertEquals(3,pages.size());
            assertEquals(pages,profile.renderPagesStreaming(source));
        }
    }
}
