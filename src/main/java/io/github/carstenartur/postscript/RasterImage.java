package io.github.carstenartur.postscript;

import java.util.Arrays;
import java.util.Objects;
import io.github.carstenartur.postscript.GraphicsModel.Matrix;

/** Immutable device-independent, row-major raster samples and image-to-page transform. */
public final class RasterImage {
    public enum Format { GRAY8(1), RGB8(3), MASK8(1);
        private final int components;
        Format(int components){this.components=components;}
    }
    private final int width,height;
    private final Format format;
    private final byte[] samples;
    private final Matrix imageToPage;
    public RasterImage(int width,int height,Format format,byte[] samples,Matrix imageToPage,long maxPixels){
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
        this.width=width;this.height=height;this.samples=samples.clone();
    }
    public int width(){return width;}
    public int height(){return height;}
    public Format format(){return format;}
    public Matrix imageToPage(){return imageToPage;}
    public int sample(int x,int y,int component){
        Objects.checkIndex(x,width);Objects.checkIndex(y,height);Objects.checkIndex(component,format.components);
        return Byte.toUnsignedInt(samples[(y*width+x)*format.components+component]);
    }
    public byte[] samples(){return samples.clone();}
    @Override public boolean equals(Object other){
        return other instanceof RasterImage image&&width==image.width&&height==image.height&&
            format==image.format&&imageToPage.equals(image.imageToPage)&&Arrays.equals(samples,image.samples);
    }
    @Override public int hashCode(){return 31*Objects.hash(width,height,format,imageToPage)+Arrays.hashCode(samples);}
}
