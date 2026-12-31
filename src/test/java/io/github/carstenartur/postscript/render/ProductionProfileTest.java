// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.render;

import io.github.carstenartur.document.analysis.PrintJob;
import io.github.carstenartur.document.analysis.PrintTool;
import io.github.carstenartur.document.print.SheetPlan;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ProductionProfileTest {
    @Test void printedFrontAndBlankBackPassOnlyInThisOrder(@TempDir Path temp) throws Exception {
        var profile=temp.resolve("duplex.properties");
        Files.writeString(profile,"blank=even-only\n");
        var input=temp.resolve("test.ps");
        String[] command={"review","ps",input.toString(),"--width","72","--height","72","--profile",profile.toString()};
        var report=new ByteArrayOutputStream();
        Files.writeString(input,"1 1 4 4 rectfill showpage showpage");
        assertEquals(0,PrintTool.run(command,report));
        assertFalse(report.toString(StandardCharsets.UTF_8).contains("\"BLANK\""));
        report.reset();
        Files.writeString(input,"showpage 1 1 4 4 rectfill showpage");
        assertEquals(1,PrintTool.run(command,report));
        assertTrue(report.toString(StandardCharsets.UTF_8).contains("\"violations\":[\"BLANK\"]"));
        var empty=new PrintJob.Coverage(PrintJob.Appearance.BLANK,0,0,Map.of(),"RGB_ESTIMATE");
        var resources=new PrintJob.Resources(0,0,0,0,0,List.of());
        for (int bad:new int[]{Integer.MIN_VALUE,-1,0})
            assertThrows(IllegalArgumentException.class,
                    ()->new PrintJob.Side(bad,72,72,resources,empty,0,0,List.of()));
    }

    @Test void duplexRequiresTheSamePositiveFinitePaperSize() {
        var plan=new SheetPlan.Builder();
        var mode=new SheetPlan.Media(SheetPlan.Sides.DUPLEX,1,1);
        assertFalse(plan.place(mode,595,842).back());
        assertFalse(plan.place(mode,Math.nextUp(595.0),842).back());
        assertFalse(plan.place(mode,Math.nextUp(595.0),Math.nextDown(842.0)).back());
        assertTrue(plan.place(mode,Math.nextUp(595.0),Math.nextDown(842.0)).back());
        for (double bad:new double[]{0.0,-0.0,-1.0,Double.NaN,Double.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class,()->plan.place(mode,595,bad));
    }
}
