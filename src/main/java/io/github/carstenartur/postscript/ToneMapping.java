package io.github.carstenartur.postscript;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/** Sampled contone transfer mapping, evaluated at installation and immutable thereafter. */
final class ToneMapping {
    final Interpreter.Procedure procedure;
    private final double[] table;
    final boolean builtin;
    ToneMapping(Interpreter.Procedure procedure,double[] table){this(procedure,table,false);}
    private ToneMapping(Interpreter.Procedure procedure,double[] table,boolean builtin){this.builtin=builtin;this.procedure=procedure;this.table=table.clone();}
    static ToneMapping identity(){return new ToneMapping(new Interpreter.Procedure(List.of()),new double[]{0,1},true);}
    static ToneMapping zero(){return new ToneMapping(Interpreter.zeroToneProcedure(),new double[]{0,0},true);}
    double value(double input){double scaled=Math.clamp(input,0,1)*(table.length-1);int i=(int)scaled;double f=scaled-i;return table[i]*(1-f)+table[Math.min(i+1,table.length-1)]*f;}
    /** A named component without an override inherits the user curve.
     * An absent component inherits the Default component (PLRM §§7.3, 7.4.6). */
    static final class ScreenTransfer {
        private static final String[] PROCESS={"Cyan","Magenta","Yellow","Black"};
        private final ToneMapping fallback;
        private final Map<String,ToneMapping> overrides;
        ScreenTransfer(ToneMapping fallback,Map<String,ToneMapping> overrides){
            this.fallback=fallback;
            // Keep explicit null entries, which suppress the fallback.
            this.overrides=new java.util.HashMap<>(overrides);
        }
        private ToneMapping curve(String name,ToneMapping user){
            ToneMapping chosen=overrides.getOrDefault(name,fallback);
            return chosen==null?user:chosen;
        }
        Transfer apply(Transfer base){
            return new Transfer(curve("Red",base.red),curve("Green",base.green),
                    curve("Blue",base.blue),curve("Gray",base.gray));
        }
        private ToneMapping component(String name,Transfer base){
            return curve(name,switch(name){
                case "Cyan" -> base.red;
                case "Magenta" -> base.green;
                case "Yellow" -> base.blue;
                case "Black" -> base.gray;
                default -> null;
            });
        }
        private static double tint(double value,ToneMapping mapping){
            // A subtractive component enters its transfer in additive form.
            if(mapping==null||mapping.builtin)return value;
            return 1-Math.clamp(mapping.value(1-value),0,1);
        }
        Ink ink(Ink source,Transfer user){
            var spot=source.spot();
            if(spot!=null){
                var values=new ArrayList<Double>(spot.names().size());
                for(int i=0;i<spot.names().size();i++)
                    values.add(tint(spot.tints().get(i),component(spot.names().get(i),user)));
                var adjusted=new Spot(spot.names(),values,spot.alternate(),spot.transform(),spot.separation());
                return new Ink(0,0,0,0,source.mode(),source.overprint(),adjusted);
            }
            return new Ink(tint(source.cyan(),component("Cyan",user)),
                    tint(source.magenta(),component("Magenta",user)),
                    tint(source.yellow(),component("Yellow",user)),
                    tint(source.black(),component("Black",user)),source.mode(),source.overprint(),null);
        }
        RasterImage raster(RasterImage image,Transfer user){
            byte[] data=null;
            for(int i=0;i<PROCESS.length;i++){
                var mapping=component(PROCESS[i],user);
                if(mapping==null||Transfer.identity(mapping))continue;
                if(data==null)data=image.samples();
                for(int j=i;j<data.length;j+=4)
                    data[j]=(byte)Math.round(255*tint((data[j]&255)/255.,mapping));
            }
            if(data==null)return image;
            return RasterImage.takeOwnership(image.width(),image.height(),image.format(),data,image.imageToPage(),
                    (long)image.width()*image.height()).withInterpolation(image.interpolate());
        }
    }

    static final class Transfer {
        final ToneMapping red,green,blue,gray;
        private final boolean identity;
        Transfer(ToneMapping red,ToneMapping green,ToneMapping blue,ToneMapping gray){this.red=red;this.green=green;this.blue=blue;this.gray=gray;this.identity=identity(red)&&identity(green)&&identity(blue)&&identity(gray);}
        static Transfer identity(){var identity=ToneMapping.identity();return new Transfer(identity,identity,identity,identity);}
        boolean isIdentity(){return identity;}
        private static boolean identity(ToneMapping t){for(int i=0;i<t.table.length;i++)if(Math.abs(t.table[i]-i/(double)(t.table.length-1))>1e-12)return false;return true;}
        Color color(Color c,boolean grayscale){
            if(grayscale){double v=Math.clamp(gray.value(c.red()),0,1);return new Color(v,v,v);}
            return new Color(Math.clamp(red.value(c.red()),0,1),Math.clamp(green.value(c.green()),0,1),Math.clamp(blue.value(c.blue()),0,1));
        }
        RasterImage raster(RasterImage image){
            if(isIdentity()||image.format()==RasterImage.Format.MASK8)return image;
            boolean grayImage=image.format()==RasterImage.Format.GRAY8,alpha=image.format()==RasterImage.Format.RGBA8;
            var format=grayImage?RasterImage.Format.GRAY8:alpha?RasterImage.Format.RGBA8:RasterImage.Format.RGB8;
            int channels=grayImage?1:alpha?4:3;
            byte[] data=new byte[Math.multiplyExact(Math.multiplyExact(image.width(),image.height()),channels)];
            for(int y=0;y<image.height();y++)for(int x=0;x<image.width();x++){
                int rgb=image.rgb(x,y),at=(y*image.width()+x)*channels;
                var c=color(new Color((rgb>>16&255)/255.,(rgb>>8&255)/255.,(rgb&255)/255.),grayImage);
                data[at]=(byte)Math.round(c.red()*255);
                if(!grayImage){data[at+1]=(byte)Math.round(c.green()*255);data[at+2]=(byte)Math.round(c.blue()*255);}
                if(alpha)data[at+3]=(byte)image.sample(x,y,3);
            }
            return RasterImage.takeOwnership(image.width(),image.height(),format,data,image.imageToPage(),(long)image.width()*image.height()).withInterpolation(image.interpolate());
        }
    }
}
