package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.*;
import io.github.carstenartur.postscript.RasterImage;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Objects;

/** One grayscale plate for a page with explicit native colorants. */
public final class InkPlateRenderer implements PageRenderer<BufferedImage> {
    static final class PlateLimit extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        PlateLimit(String message) { super(message); }
    }

    private final String colorant;
    private final Java2DRenderer rasterizer;
    private final long maxPixels;
    public InkPlateRenderer(String colorant,double pixelsPerPoint,long maxPixels){
        this.colorant=Objects.requireNonNull(colorant);
        if(colorant.isEmpty()||colorant.equals("None")||colorant.equals("All"))
            throw new IllegalArgumentException("Expected a process or spot colorant");
        this.maxPixels=maxPixels;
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
        BufferedImage result=null;
        long remaining=Math.max(8_000_000L,maxPixels);
        long rasterBudget=remaining;
        for(var mark:page.drawings()){
            if(mark.ink()==null||mark.shading()!=null)
                throw new IllegalArgumentException("Plate requires native CMYK, Separation or DeviceN marks");
            var raster=mark.raster();
            boolean process=raster!=null&&raster.format()==RasterImage.Format.CMYK8;
            // OPM 1 does not suppress zero process components in sampled images.
            double tint=coverage(mark.ink());
            if(process&&java.util.List.of("Cyan","Magenta","Yellow","Black").contains(colorant))tint=0;
            if(tint<0)continue;
            Threshold selected=mark.threshold()==null?null:mark.threshold().forPlate(colorant);
            if(marks.isEmpty())screen=selected;
            else if(!Objects.equals(screen,selected)){
                result=composite(result,new Page(marks,page.pageSize(),page.sides()),viewport,screen);
                long pixels=(long)result.getWidth()*result.getHeight();
                remaining-=pixels;
                if(remaining<pixels)throw new PlateLimit("limitcheck: plate layers");
                marks.clear();
                screen=selected;
            }
            double v=1-Math.clamp(tint,0,1);
            if(raster!=null){
                if(!process&&raster.format()!=RasterImage.Format.MASK8)throw new IllegalArgumentException("Unsupported plate raster");
                rasterBudget-=(long)raster.width()*raster.height();
                if(rasterBudget<0)throw new PlateLimit("limitcheck: plate samples");
                marks.add(Drawing.image(process?raster.processPlate(colorant,maxPixels):raster,new Color(v,v,v),mark.clip()));
                continue;
            }
            marks.add(new Drawing(mark.path(),mark.paint(),new Color(v,v,v),mark.lineWidth(),mark.strokeMatrix(),
                    mark.miterLimit(),mark.lineCap(),mark.lineJoin(),mark.dash(),mark.dashOffset(),mark.clip()));
        }
        return composite(result,new Page(marks,page.pageSize(),page.sides()),viewport,screen);
    }
    private BufferedImage composite(BufferedImage result,Page page,Viewport viewport,Threshold screen){
        var image=rasterizer.render(page,viewport);
        if(screen!=null&&(screen.width()<1||screen.height()<1||(long)screen.width()*screen.height()!=screen.values().length()))
            throw new IllegalArgumentException("Invalid threshold dimensions");
        for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++){
            int pixel=image.getRGB(x,y);
            int density=255-(pixel&255);
            int alpha=pixel>>>24;
            if(screen!=null){
                int pos=(y%screen.height())*screen.width()+x%screen.width();
                density=density>0&&density>=screen.values().charAt(pos)?255:0;
            }
            int paper=result==null?255:result.getRGB(x,y)&255;
            int value=((255-density)*alpha+paper*(255-alpha)+127)/255;
            image.setRGB(x,y,0xff000000|value*0x010101);
        }
        return image;
    }
}
