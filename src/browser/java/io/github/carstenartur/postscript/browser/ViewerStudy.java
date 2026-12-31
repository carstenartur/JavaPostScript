// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.document.analysis.ColorReview;
import io.github.carstenartur.document.analysis.PageMetrics;
import io.github.carstenartur.document.analysis.FormStudy;
import io.github.carstenartur.document.analysis.JobReports;
import io.github.carstenartur.document.analysis.PrintJob;
import io.github.carstenartur.document.analysis.StudySink;
import io.github.carstenartur.postscript.render.PostScriptPage;
import io.github.carstenartur.postscript.render.PostScriptSource;

/** Per-worker inspection. Copy only bounded descriptions of borrowed graphics. */
final class ViewerStudy implements StudySink {
    private final BrowserApi.ReviewSink output;
    private final SheetMetadata sheet=new SheetMetadata();
    private final TextMetadata text=new TextMetadata();
    private final FormStudy forms=new FormStudy();
    private final ResourceMetadata resources=new ResourceMetadata();
    private PageMetrics metrics;
    private ColorReview.Region region;
    private int width;
    private int[] offsets=new int[256];
    private String sources="[]";

    ViewerStudy(BrowserApi.ReviewSink output) { this.output=output; }

    final PostScriptSource.TextCapture capture=new PostScriptSource.TextCapture() {
        @Override public void font(String name,boolean substitute,int mapped,int missing) {
            resources.font(name,substitute,mapped,missing);
        }
        @Override public void erased() { resources.erased(); }
        @Override public void runStart(int drawing) { text.runStart(drawing); }
        @Override public void paintOrigin(int drawing,int offset) {
            if (drawing>=262144) return;
            if (drawing>=offsets.length) offsets=java.util.Arrays.copyOf(offsets,offsets.length*2);
            offsets[drawing]=offset;
        }
        @Override public void accept(PostScriptPage page) {
            resources.capture(page);
            text.capture(page);
            sheet.capture(page);
            var drawings=page.model().drawings();
            var out=new StringBuilder("[");
            int count=0;
            for (int i=0;i<drawings.size() && count<16;i++) {
                var d=drawings.get(i);
                var c=d.color();
                if (d.raster()==null && d.shading()==null
                        && (c==null || c.red()==c.green() && c.green()==c.blue())) continue;
                if (count++>0) out.append(',');
                out.append('[').append(i).append(',').append(i<offsets.length ? offsets[i] : -1).append(']');
            }
            sources=out.append(']').toString();
        }
    };

    @Override public void beginSide(int columns,int rows) {
        forms.beginSide(columns,rows);
        width=columns;
        region=new ColorReview.Region();
    }
    @Override public void strip(int top,int rows,int[] pixels) {
        forms.strip(top,rows,pixels);
        region.add(top,width,rows,pixels);
    }
    @Override public void metrics(PageMetrics value) { metrics=value; }
    @Override public void accept(PrintJob.Side side) {
        var b=region.bounds();
        String box=b==null ? "null" : "["+b.x()+","+b.y()+","+b.width()+","+b.height()+"]";
        output.accept(JobReports.pageJson(side),"{\"sheet\":"+sheet.metadata()
                +",\"forms\":"+forms.finishSide(side.number())+",\"metrics\":"+metrics.json()
                +",\"resourceAudit\":"+resources.metadata()
                +",\"textIndex\":"+text.metadata()+",\"colorBox\":"+box+",\"sources\":"+sources+"}");
    }
}
