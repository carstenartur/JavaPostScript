// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.Interpreter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlateProofTest {
    @Test void nativeOverprintIncludesVarnishAndCalibratesOnlySuppliedInks() throws Exception {
        String source=Files.readString(Path.of("benchmarks/plate-overprint.ps"));
        var model=new Interpreter(100000).renderPages(source).getFirst();
        var page=new PostScriptPage(model,100,20);
        var plates=new ArrayList<String>();
        var report=PlateProof.render(page,72,180,Map.of("Varnish",4.0),
                (name,image)->plates.add(name),image->assertEquals(0xd2004e,image.getRGB(65,10)&0xffffff));
        assertEquals(java.util.List.of("Cyan","Magenta","Yellow","Black","Varnish"),plates);
        assertEquals(1,report.grams().size());
        assertEquals(report.coverage().get("Varnish")*2000*Math.pow(.0254/72,2)*4,report.grams().get("Varnish"),1e-10);
        assertTrue(report.peakPercent()>=200);
        assertTrue(report.overLimit()>=400);
        assertThrows(IllegalArgumentException.class,()->PlateProof.render(page,0,180,Map.of(),(n,p)->{},m->{}));
    }
}
