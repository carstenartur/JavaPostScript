package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.*;
import java.awt.BasicStroke;
import java.awt.image.BufferedImage;

// PLRM §§4.4 and 7.5.1 guide stroke geometry and scan conversion. Fast paths are local.
final class PostScriptRasterizer extends io.github.carstenartur.document.desktop.PolygonRasterizer {
    private final ClipWindow clips;
    PostScriptRasterizer(BufferedImage image,double scale,double left,double top){
        this(image,scale,left,top,new ClipWindow());
    }
    private PostScriptRasterizer(BufferedImage image,double scale,double left,double top,ClipWindow clips){
        super(image,scale,left,top,clips);
        this.clips=clips;
    }
    boolean clip(Clip clip){
        return clips.set(clip,width,height,scale,tx,ty);
    }

    // Drop exact duplicates only. Treat the two signed zeros as one
    // coordinate without collapsing narrow but nonzero edges.
    boolean line(Drawing d,BasicStroke stroke,int rgb){
        var m=d.strokeMatrix();
        if(d.path().size()!=2||!d.dash().isEmpty()||d.lineCap()==BasicStroke.CAP_ROUND
                ||m.b()!=0||m.c()!=0||Double.compare(Math.abs(m.a()),Math.abs(m.d()))!=0
                ||!(d.path().get(0) instanceof Move a)||!(d.path().get(1) instanceof Line b))return false;
        return line(a.point().x(),a.point().y(),b.point().x(),b.point().y(),
                stroke.getLineWidth()*Math.abs(m.a()),d.clip()!=null,d.lineCap()==BasicStroke.CAP_SQUARE,rgb);
    }
}
