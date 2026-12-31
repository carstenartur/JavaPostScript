// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.document.analysis.ResourceAudit;
import io.github.carstenartur.postscript.render.PostScriptPage;

/** Keep painted font usage across copypage until erasepage or showpage. */
final class ResourceMetadata {
    private ResourceAudit current=new ResourceAudit();
    private int remaining=2_000_000;
    private String data="null";

    void font(String name,boolean substitute,int mapped,int missing) {
        if (remaining>0) current.font(name,substitute,mapped,missing);
    }
    void erased() { current=new ResourceAudit(); }
    void capture(PostScriptPage page) {
        if (remaining>0) {
            var audit=new ResourceAudit();
            audit.includeFonts(current);
            for (var mark:page.model().drawings()) {
                var image=mark.raster();
                if (image!=null) audit.image(image.width(),image.height());
            }
            data=audit.json();
            remaining-=data.length();
            if (remaining>=0) return;
        }
        data="{\"truncated\":true}";
    }
    String metadata() { return data; }
}
