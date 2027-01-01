package io.github.carstenartur.postscript.render;

import io.github.carstenartur.document.DocumentJob;
import io.github.carstenartur.document.analysis.JobAnalyzer;
import io.github.carstenartur.document.analysis.PrintJob;
import io.github.carstenartur.document.desktop.PrintRaster;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.RasterImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;

// PLRM §§4.8.5 and 6.2 supply overprint and page device semantics. Coverage is estimated.
/** JVM print analysis. Callers own the input and select limits, media defaults and resolution. */
public final class PostScriptAnalysis {
    private PostScriptAnalysis() {}

    public static PrintJob analyze(Interpreter vm, InputStream input, double width, double height, int dpi,
                                   boolean nativePlates) throws IOException {
        if (dpi<1 || dpi>1200) throw new IllegalArgumentException("Invalid dpi");
        var pages=new ArrayList<PrintJob.Side>();
        var current=new PostScriptPage[1];
        var source=PostScriptSource.analysis(vm,input,width,height,true,page->current[0]=page);
        JobAnalyzer.scan(source,DocumentJob.Limits.DEFAULT,0,0,dpi,new PrintRaster.Session(),side->{
            pages.add(nativePlates ? plates(current[0],side,dpi) : side);
            current[0]=null;
        });
        return new PrintJob(pages);
    }

    private static PrintJob.Side fallback(PrintJob.Side side) {
        var findings=new ArrayList<>(side.findings());
        findings.add(new PrintJob.Finding(PrintJob.Severity.WARNING,"NO_SEPARATION",
                "Native plates unavailable for this page. Display estimate only.",-1));
        return replace(side,side.coverage(),findings);
    }

    private static PrintJob.Side replace(PrintJob.Side side, PrintJob.Coverage coverage,
                                         List<PrintJob.Finding> issues) {
        return new PrintJob.Side(side.number(),side.width(),side.height(),side.resources(),
                coverage,side.interpretationNanos(),side.rasterNanos(),issues);
    }

    static java.util.Set<String> plateNames(PostScriptPage page) {
        var names=new LinkedHashSet<>(List.of("Cyan","Magenta","Yellow","Black"));
        for (var mark:page.model().drawings()) {
            var ink=mark.ink();
            if (ink==null || mark.shading()!=null) return java.util.Set.of();
            if (ink.spot()!=null) {
                for (String name:ink.spot().names()) {
                    if (name.isEmpty()) return java.util.Set.of();
                    if (!name.equals("All") && !name.equals("None")) names.add(name);
                    if (names.size()>32 || name.length()>128) return java.util.Set.of();
                }
            }
            if (mark.raster()!=null && mark.raster().format()!=RasterImage.Format.MASK8
                    && mark.raster().format()!=RasterImage.Format.CMYK8) return java.util.Set.of();
        }
        return java.util.Collections.unmodifiableSet(names);
    }

    private static PrintJob.Side plates(PostScriptPage page, PrintJob.Side side, int dpi) {
        var names=plateNames(page);
        if (names.isEmpty()) return fallback(side);
        var values=new LinkedHashMap<String,Double>();
        var viewport=new Viewport(0,0,page.width(),page.height());
        double scale=dpi/72.0;
        if (Math.ceil(page.width()*scale)*Math.ceil(page.height()*scale)>16_000_000) return fallback(side);
        for (String name:names) {
            java.awt.image.BufferedImage plate;
            try {
                plate=new InkPlateRenderer(name,scale,16_000_000).render(page.model(),viewport);
            } catch (InkPlateRenderer.PlateLimit exhausted) {
                return fallback(side);
            }
            long sum=0;
            for (int y=0;y<plate.getHeight();y++) for (int x=0;x<plate.getWidth();x++)
                sum+=255-(plate.getRGB(x,y)&255);
            values.put(name,sum/(255.0*plate.getWidth()*plate.getHeight()));
        }
        var visible=side.coverage();
        var result=new PrintJob.Coverage(visible.appearance(),visible.marked(),visible.colored(),values,"NATIVE_PLATES");
        var findings=new ArrayList<>(side.findings());
        if (visible.appearance()!=PrintJob.Appearance.COLOR &&
                values.entrySet().stream().anyMatch(e->!e.getKey().equals("Black") && e.getValue()>0))
            findings.add(new PrintJob.Finding(PrintJob.Severity.WARNING,"NON_BLACK_INK",
                    "Neutral preview includes other plates than black",-1));
        return replace(side,result,findings);
    }
}
