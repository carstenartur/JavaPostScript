package io.github.carstenartur.postscript;

import java.util.Arrays;
import java.util.Objects;
import io.github.carstenartur.postscript.GraphicsModel.Matrix;

/** Immutable device-independent, row-major raster samples and image-to-page transform. */
public final class RasterImage {
    public enum Format { GRAY8(1), RGB8(3), CMYK8(4), MASK8(1), RGBA8(4);
        private final int components;
        Format(int components){this.components=components;}
        public int components(){return components;}
    }
    private final boolean interpolate;
    public boolean interpolate(){return interpolate;}
    private RasterImage(RasterImage image,boolean interpolate){
        this.width=image.width;this.height=image.height;this.samples=image.samples;
        this.format=image.format;this.imageToPage=image.imageToPage;this.interpolate=interpolate;
    }
    RasterImage withInterpolation(boolean enabled){return enabled==interpolate?this:new RasterImage(this,enabled);}
    private final int width,height;
    private final Format format;
    private final byte[] samples;
    private final Matrix imageToPage;
    public RasterImage(int width,int height,Format format,byte[] samples,Matrix imageToPage,long maxPixels){
        this(width,height,format,samples,imageToPage,maxPixels,false);
    }
    /** Only interpreter-owned arrays with no exposed aliases may bypass the defensive copy. */
    static RasterImage takeOwnership(int width,int height,Format format,byte[] samples,Matrix imageToPage,long maxPixels){
        return new RasterImage(width,height,format,samples,imageToPage,maxPixels,true);
    }
    private RasterImage(int width,int height,Format format,byte[] samples,Matrix imageToPage,long maxPixels,boolean owned){
        this.format=Objects.requireNonNull(format);
        this.imageToPage=Objects.requireNonNull(imageToPage);
        long pixels=(long)width*height;
        if(width<=0||height<=0||maxPixels<=0||pixels>maxPixels||pixels>Integer.MAX_VALUE/format.components)
            throw new IllegalArgumentException("limitcheck");
        if(samples.length!=pixels*format.components)throw new IllegalArgumentException("rangecheck");
        if(!Double.isFinite(imageToPage.a())||!Double.isFinite(imageToPage.b())||
           !Double.isFinite(imageToPage.c())||!Double.isFinite(imageToPage.d())||
           !Double.isFinite(imageToPage.e())||!Double.isFinite(imageToPage.f()))
            throw new IllegalArgumentException("undefinedresult");
        this.interpolate=false;this.width=width;this.height=height;this.samples=owned?samples:samples.clone();
    }
    public int width(){return width;}
    public int height(){return height;}
    public Format format(){return format;}
    public Matrix imageToPage(){return imageToPage;}
    public int sample(int x,int y,int component){
        Objects.checkIndex(x,width);Objects.checkIndex(y,height);Objects.checkIndex(component,format.components);
        return Byte.toUnsignedInt(samples[(y*width+x)*format.components+component]);
    }
    /** Packed RGB in the same unprofiled fallback color space as vector colors. */
    public int rgb(int x,int y){
        int first=sample(x,y,0);
        return switch(format){
            case GRAY8,MASK8 -> first*0x010101;
            case RGB8,RGBA8 -> first<<16|sample(x,y,1)<<8|sample(x,y,2);
            case CMYK8 -> {int k=sample(x,y,3);yield (255-Math.min(255,first+k))<<16|(255-Math.min(255,sample(x,y,1)+k))<<8|(255-Math.min(255,sample(x,y,2)+k));}
        };
    }
    /** Grayscale proof of a native CMYK channel. An absent spot knocks out to paper. */
    public RasterImage processPlate(String name,long limit){
        if(format!=Format.CMYK8)throw new IllegalArgumentException("Expected CMYK");
        if((long)width*height>limit)throw new IllegalArgumentException("Raster limit");
        int channel=switch(name){
            case "Cyan"->0;case "Magenta"->1;case "Yellow"->2;case "Black"->3;default->-1;
        };
        byte[] plate=new byte[width*height];
        for(int i=0;i<plate.length;i++)plate[i]=channel<0?(byte)255:(byte)~samples[4*i+channel];
        return takeOwnership(width,height,Format.GRAY8,plate,imageToPage,limit).withInterpolation(interpolate);
    }
    public byte[] samples(){return samples.clone();}
    @Override public boolean equals(Object other){
        return other instanceof RasterImage image&&interpolate==image.interpolate&&width==image.width&&height==image.height&&
            format==image.format&&imageToPage.equals(image.imageToPage)&&Arrays.equals(samples,image.samples);
    }
    @Override public int hashCode(){return 31*Objects.hash(width,height,format,imageToPage,interpolate)+Arrays.hashCode(samples);}
}
