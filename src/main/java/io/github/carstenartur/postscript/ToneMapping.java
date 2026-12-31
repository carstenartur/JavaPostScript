package io.github.carstenartur.postscript;

import java.util.List;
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
    /** Null entries inherit the current settransfer/setcolortransfer procedure. */
    record ScreenTransfer(ToneMapping red,ToneMapping green,ToneMapping blue,ToneMapping gray){
        Transfer apply(Transfer base){
            return new Transfer(red==null?base.red:red,green==null?base.green:green,
                    blue==null?base.blue:blue,gray==null?base.gray:gray);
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
