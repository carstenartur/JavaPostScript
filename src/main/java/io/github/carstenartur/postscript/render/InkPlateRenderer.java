package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Objects;

/** One grayscale plate for a vector page with explicit native colorants. */
public final class InkPlateRenderer implements PageRenderer<BufferedImage> {
    private final String colorant;
    private final Java2DRenderer rasterizer;
    public InkPlateRenderer(String colorant,double pixelsPerPoint,long maxPixels){
        this.colorant=Objects.requireNonNull(colorant);
        if(colorant.isEmpty()||colorant.equals("None")||colorant.equals("All"))
            throw new IllegalArgumentException("Expected a process or spot colorant");
        rasterizer=new Java2DRenderer(pixelsPerPoint,maxPixels);
    }
    // Negative values leave the earlier mark intact. Zero paints paper white.
    private double coverage(Ink ink){
        if(ink.spot()!=null){
            var spot=ink.spot();
            int index=spot.names().indexOf(colorant);
            if(index<0)index=spot.names().indexOf("All");
            if(index>=0)return spot.tints().get(index);
            return ink.overprint()?-1:0;
        }
        double value=switch(colorant){
            case "Cyan"->ink.cyan();
            case "Magenta"->ink.magenta();
            case "Yellow"->ink.yellow();
            case "Black"->ink.black();
            default->ink.overprint()?-1:0;
        };
        return value==0&&ink.overprint()&&ink.mode()?-1:value;
    }
    @Override public BufferedImage render(Page page,Viewport viewport){
        var marks=new ArrayList<Drawing>();
        Threshold screen=null;
        for(var mark:page.drawings()){
            if(mark.ink()==null||mark.raster()!=null||mark.shading()!=null)
                throw new IllegalArgumentException("Plate requires native CMYK, Separation or DeviceN vector marks");
            double tint=coverage(mark.ink());
            if(tint<0)continue;
            if(marks.isEmpty())screen=mark.threshold();
            else if(!Objects.equals(screen,mark.threshold()))throw new IllegalArgumentException("Mixed threshold screens");
            double v=1-Math.clamp(tint,0,1);
            marks.add(new Drawing(mark.path(),mark.paint(),new Color(v,v,v),mark.lineWidth(),mark.strokeMatrix(),
                    mark.miterLimit(),mark.lineCap(),mark.lineJoin(),mark.dash(),mark.dashOffset(),mark.clip()));
        }
        var image=rasterizer.render(new Page(marks,page.pageSize(),page.sides()),viewport);
        if(screen!=null&&(screen.width()<1||screen.height()<1||(long)screen.width()*screen.height()!=screen.values().length()))
            throw new IllegalArgumentException("Invalid threshold dimensions");
        for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++){
            int pixel=image.getRGB(x,y);
            int density=((255-(pixel&255))*(pixel>>>24)+127)/255;
            if(screen!=null){
                int pos=(y%screen.height())*screen.width()+x%screen.width();
                density=density>0&&density>=screen.values().charAt(pos)?255:0;
            }
            image.setRGB(x,y,0xff000000|(255-density)*0x010101);
        }
        return image;
    }
}
