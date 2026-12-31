// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.document.analysis.TextIndex;
import io.github.carstenartur.postscript.GraphicsModel;
import io.github.carstenartur.postscript.render.PostScriptPage;
import java.util.ArrayList;
import java.util.List;

/** Ephemeral per-scan text positions. Never hold a reference to a completed page. */
final class TextMetadata {
    private final List<Integer> starts=new ArrayList<>();
    private int textLeft=4_000_000, boxesLeft=2_000_000;
    private String data="null";

    void runStart(int drawing) { starts.add(drawing); }
    String metadata() { return data; }

    void capture(PostScriptPage page) {
        try {
            var runs=page.structure().nodes();
            if (runs.isEmpty()) { data="null"; return; }
            if (textLeft==0) { data="{\"truncated\":true}"; return; }
            var drawings=page.model().drawings();
            var index=new TextIndex.Builder();
            int left=250_000;
            for (int i=0;i<runs.size();i++) {
                var bounds=new Bounds();
                if (starts.size()==runs.size()) {
                    int end=i+1<starts.size() ? starts.get(i+1) : drawings.size();
                    for (int j=starts.get(i);j<end && j<drawings.size() && left>0;j++) {
                        var mark=drawings.get(j);
                        if (!mark.textOutline()) break;
                        var box=mark.glyphBounds();
                        if (box!=null) {
                            bounds.move(box.minX(),box.minY());
                            bounds.move(box.maxX(),box.maxY());
                            left--;
                        } else {
                            left-=mark.path().size();
                            if (left>=0) GraphicsModel.traverse(mark.path(),bounds);
                        }
                    }
                }
                index.add(runs.get(i).text(),left<=0 ? null : bounds.box(page.height()));
            }
            var value=index.build();
            String plain=value.viewerJson(0);
            if (plain.length()>textLeft) { data="{\"truncated\":true}"; textLeft=0; return; }
            textLeft-=plain.length();
            data=boxesLeft>0 ? value.viewerJson(boxesLeft) : plain;
            boxesLeft-=data.length()-plain.length();
        } finally {
            starts.clear();
        }
    }

    private static final class Bounds implements GraphicsModel.PathSink {
        private double x0=Double.POSITIVE_INFINITY,y0=x0,x1=Double.NEGATIVE_INFINITY,y1=x1;
        public void move(double x,double y) {
            x0=Math.min(x0,x); y0=Math.min(y0,y);
            x1=Math.max(x1,x); y1=Math.max(y1,y);
        }
        public void line(double x,double y) { move(x,y); }
        public void curve(double a,double b,double c,double d,double x,double y) {
            move(a,b); move(c,d); move(x,y);
        }
        public void close() {}
        TextIndex.Box box(double height) {
            if (!(x1>x0 && y1>y0) || x0 < -1e6 || y0 < -1e6 || x1 > 1e6 || y1 > 1e6) return null;
            int top=(int)Math.floor(height-y1),bottom=(int)Math.ceil(height-y0);
            return bottom<=top ? null : new TextIndex.Box((int)Math.floor(x0),top,(int)Math.ceil(x1),bottom);
        }
    }
}
