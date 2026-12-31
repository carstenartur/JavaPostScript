package io.github.carstenartur.postscript.render;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;

/** PLRM §7.5.1. Intersect pixel sets after scan-converting each clip separately. */
final class RasterClip {
    private static final int MAX_INPUT=1024,MAX_WORK=16_000_000,MAX_RECTS=65_536;
    private final Area area;
    private final Path2D.Double pixels=new Path2D.Double();
    private int remaining;
    private int rectangles=MAX_RECTS;

    private RasterClip(Area area,int edges){
        this.area=area;
        remaining=MAX_WORK/Math.max(1,edges);
    }

    static void apply(Graphics2D graphics,Path2D path,int width,int height){
        // Keep the native path fallback for excessively complex contours.
        if(count(path,MAX_INPUT)>MAX_INPUT){graphics.clip(path);return;}
        var matrix=graphics.getTransform();
        var device=matrix.createTransformedShape(path);
        var bounds=device.getBounds2D();
        if(!bounds.intersects(0,0,width,height)){
            graphics.clip(new Rectangle());
            return;
        }
        // Avoid unbounded coordinates during winding normalization.
        if(!(bounds.getWidth()<1e8&&bounds.getHeight()<1e8)){
            graphics.clip(path);
            return;
        }
        // Normalize winding, implicit closing edges and coincident contours.
        // Never dilate the original edges of holes or zero-area subpaths.
        var area=new Area(device);
        var box=area.getBounds().intersection(new Rectangle(width,height));
        if(box.isEmpty()){
            graphics.clip(new Rectangle());
            return;
        }
        java.awt.Shape mask=box;
        if(!area.isRectangular()){
            var clip=new RasterClip(area,count(area,MAX_WORK));
            if(!clip.cover(box.x,box.y,box.width,box.height)){
                graphics.clip(path);
                return;
            }
            mask=clip.pixels;
        }
        graphics.setTransform(new AffineTransform());
        try{graphics.clip(mask);}
        finally{graphics.setTransform(matrix);}
    }

    private static int count(java.awt.Shape shape,int max){
        var it=shape.getPathIterator(null);
        int n=0;
        while(!it.isDone()&&n<=max){n++;it.next();}
        return n;
    }

    // Visit only blocks crossed by a boundary. A large interior needs
    // just one rectangle. The longer side halves at every split.
    private boolean cover(int x,int y,int width,int height){
        if(--remaining<0)return false;
        if(!area.intersects(x,y,width,height))return true;
        if(width==1&&height==1||area.contains(x,y,width,height)){
            if(--rectangles<0)return false;
            pixels.append(new Rectangle(x,y,width,height),false);
            return true;
        }
        if(width>=height){
            int half=width/2;
            return cover(x,y,half,height)&&cover(x+half,y,width-half,height);
        }
        int half=height/2;
        return cover(x,y,width,half)&&cover(x,y+half,width,height-half);
    }
}
