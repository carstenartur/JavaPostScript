package io.github.carstenartur.postscript;

import java.util.Arrays;
import java.util.Objects;
import io.github.carstenartur.postscript.GraphicsModel.Matrix;

/**
 * Immutable device-independent, row-major raster samples and image-to-page transform.
 *
 * PLRM §§4.10.2–4.10.3 specify the sample order and source coordinate system. The formats here
 * describe decoded storage for rendering.
 */
public final class RasterImage {
    public enum Format { GRAY8(1), RGB8(3), CMYK8(4), MASK8(1), RGBA8(4);
        private final int components;
        Format(int components){this.components=components;}
        public int components(){return components;}
    }
    // A cached Type 3 glyph retains its original, unsnapped placement.
    private final GraphicsModel.Point glyphOrigin;
    private final Object prototype;
    public GraphicsModel.Point glyphOrigin(){return glyphOrigin;}
    public Object glyphPrototype(){return prototype;}
    private final boolean interpolate;
    public boolean interpolate(){return interpolate;}
    private RasterImage(RasterImage image,boolean interpolate){
        this.glyphOrigin=image.glyphOrigin;this.prototype=image.prototype;
        this.width=image.width;this.height=image.height;this.samples=image.samples;
        this.format=image.format;this.imageToPage=image.imageToPage;this.interpolate=interpolate;
    }
    RasterImage(RasterImage source,GraphicsModel.Point origin){
        width=source.width;height=source.height;format=source.format;samples=source.samples;
        interpolate=source.interpolate;glyphOrigin=origin;
        prototype=source.prototype==null?new Object():source.prototype;
        var m=source.imageToPage;
        var old=source.glyphOrigin;
        imageToPage=old==null?m:new Matrix(m.a(),m.b(),m.c(),m.d(),
                m.e()+(origin.x()-old.x()),m.f()+(origin.y()-old.y()));
        if(!Double.isFinite(imageToPage.e())||!Double.isFinite(imageToPage.f()))
            throw new IllegalArgumentException("undefinedresult");
    }
    RasterImage firstRows(int count){
        if(count==height)return this;
        if(count<1||count>height)throw new IllegalArgumentException("rangecheck");
        return takeOwnership(width,count,format,Arrays.copyOf(samples,width*count*format.components()),
                imageToPage,(long)width*count).withInterpolation(interpolate);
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
        this.glyphOrigin=null;this.prototype=null;this.interpolate=false;this.width=width;this.height=height;this.samples=owned?samples:samples.clone();
    }
    static void checkRasterSize(int columns,int rows,long maxPixels,String kind){
        if(columns<=0||rows<=0||(long)columns*rows>Math.min(maxPixels,Integer.MAX_VALUE/4))
            throw new IllegalArgumentException("limitcheck: "+kind+" raster");
    }
    public int width(){return width;}
    public int height(){return height;}
    public Format format(){return format;}
    public Matrix imageToPage(){return imageToPage;}
    /** Independent read-only view of the interleaved samples in row-major order. */
    public java.nio.ByteBuffer sampleView(){return java.nio.ByteBuffer.wrap(samples).asReadOnlyBuffer();}
    public int sample(int x,int y,int component){
        Objects.checkIndex(x,width);Objects.checkIndex(y,height);Objects.checkIndex(component,format.components);
        return Byte.toUnsignedInt(samples[(y*width+x)*format.components+component]);
    }
    public int argb(int index,int maskRgb){
        Objects.checkIndex(index,width*height);
        return switch(format){
            case MASK8 -> samples[index]<<24|(maskRgb&0xffffff);
            case GRAY8 -> 0xff000000|(samples[index]&255)*0x010101;
            case RGB8 -> 0xff000000|(samples[index*3]&255)<<16|(samples[index*3+1]&255)<<8|(samples[index*3+2]&255);
            case RGBA8 -> samples[index*4+3]<<24|(samples[index*4]&255)<<16|(samples[index*4+1]&255)<<8|(samples[index*4+2]&255);
            case CMYK8 -> 0xff000000|rgb(index%width,index/width);
        };
    }

    /** Expand into a caller-owned ARGB buffer. The low 24 bits of maskRgb color stencil pixels. */
    public void copyArgb(int[] target,int maskRgb){
        int count=width*height;
        Objects.checkFromIndexSize(0,count,target.length);
        // Keep the format decision outside the inner loops and access consecutive samples.
        switch(format){
            case GRAY8 -> {
                for(int i=0;i<count;i++)target[i]=0xff000000|(samples[i]&255)*0x010101;
            }
            case MASK8 -> {
                int rgb=maskRgb&0xffffff;
                for(int i=0;i<count;i++)target[i]=(samples[i]<<24)|rgb;
            }
            case RGB8 -> {
                for(int i=0,j=0;i<count;i++,j+=3)
                    target[i]=0xff000000|((samples[j]&255)<<16)|((samples[j+1]&255)<<8)|(samples[j+2]&255);
            }
            case RGBA8 -> {
                for(int i=0,j=0;i<count;i++,j+=4)
                    target[i]=(samples[j+3]<<24)|((samples[j]&255)<<16)|((samples[j+1]&255)<<8)|(samples[j+2]&255);
            }
            case CMYK8 -> {
                for(int i=0,j=0;i<count;i++,j+=4)
                    target[i]=0xff000000|cmyk(j);
            }
        }
    }
    private int cmyk(int at){
        int k=samples[at+3]&255;
        return (255-Math.min(255,(samples[at]&255)+k))<<16
                |(255-Math.min(255,(samples[at+1]&255)+k))<<8
                |(255-Math.min(255,(samples[at+2]&255)+k));
    }
    /** Packed RGB in the same unprofiled fallback color space as vector colors. */
    public int rgb(int x,int y){
        int first=sample(x,y,0);
        return switch(format){
            case GRAY8,MASK8 -> first*0x010101;
            case RGB8,RGBA8 -> first<<16|sample(x,y,1)<<8|sample(x,y,2);
            case CMYK8 -> cmyk(4*(y*width+x));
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
            Objects.equals(glyphOrigin,image.glyphOrigin)&&format==image.format&&imageToPage.equals(image.imageToPage)&&Arrays.equals(samples,image.samples);
    }
    @Override public int hashCode(){return 31*Objects.hash(width,height,format,imageToPage,interpolate,glyphOrigin)+Arrays.hashCode(samples);}
}
