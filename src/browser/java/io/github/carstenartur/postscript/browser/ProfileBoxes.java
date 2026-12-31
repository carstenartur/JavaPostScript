package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.postscript.ExecutionProfile;
import io.github.carstenartur.postscript.GraphicsModel;

/** Approximate page-space control boxes for opted-in drawing traces.
 * Do not replay a drawing, evaluate a shading or serialize path data. */
final class ProfileBoxes implements GraphicsModel.PathSink {
    private double left=Double.POSITIVE_INFINITY, bottom=Double.POSITIVE_INFINITY;
    private double right=Double.NEGATIVE_INFINITY, top=Double.NEGATIVE_INFINITY;

    @Override public void move(double x,double y) {
        left=Math.min(left,x);
        bottom=Math.min(bottom,y);
        right=Math.max(right,x);
        top=Math.max(top,y);
    }
    @Override public void line(double x,double y) { move(x,y); }
    @Override public void curve(double a,double b,double c,double d,double e,double f) {
        move(a,b);
        move(c,d);
        move(e,f);
    }
    @Override public void close() {}

    static void append(StringBuilder out,ExecutionProfile profile) {
        var drawings=profile.frame().page().drawings();
        int remaining=100_000;
        boolean comma=false;
        for (int i=0;i<Math.min(512,profile.drawings().size());i++) {
            var drawing=drawings.get(i);
            var box=new ProfileBoxes();
            var image=drawing.raster();
            if (image!=null) {
                for (int j=0;j<4;j++) {
                    var p=image.imageToPage().apply((j&1)*image.width(),(j>>1)*image.height());
                    box.move(p.x(),p.y());
                }
            } else {
                var path=drawing.path();
                if (path.size()>remaining) continue;
                remaining-=path.size();
                GraphicsModel.traverse(path,box);
            }
            if (!Double.isFinite(box.left+box.bottom+box.right+box.top)) continue;
            if (comma) out.append(',');
            comma=true;
            out.append('[').append(i+1).append(',').append(profile.drawings().get(i).offset())
                    .append(',').append(box.left).append(',').append(box.bottom)
                    .append(',').append(box.right).append(',').append(box.top).append(']');
        }
    }
}
