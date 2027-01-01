package io.github.carstenartur.postscript.render;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.image.SinglePixelPackedSampleModel;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

// PNG 2nd edition §§11.2.3 and 11.3.2.1 define PLTE entries and tRNS alpha values.
/** Exact straight ARGB dictionary. Abandon indexing before IHDR on overflow. */
final class PngPalette {
    private final int[] slots=new int[1024],colors=new int[256];
    private int size;

    static PngPalette find(BufferedImage image){
        var raster=image.getRaster();
        var data=(DataBufferInt)raster.getDataBuffer();
        var model=(SinglePixelPackedSampleModel)raster.getSampleModel();
        int[] pixels=data.getData();
        int start=data.getOffset()+model.getOffset(-raster.getSampleModelTranslateX(),-raster.getSampleModelTranslateY());
        int stride=model.getScanlineStride();
        var palette=new PngPalette();
        for(int y=0;y<image.getHeight();y++,start+=stride){
            int end=start+image.getWidth();
            if(y>0&&Arrays.mismatch(pixels,start,end,pixels,start-stride,end-stride)<0)continue;
            for(int i=start;i<end;i=next(pixels,i,end)){
                if(palette.index(pixels[i],true)<0)return null;
            }
        }
        return palette;
    }

    static int next(int[] pixels,int i,int end){
        if(i+1==end||pixels[i]!=pixels[i+1])return i+1;
        int run=Arrays.mismatch(pixels,i,end-1,pixels,i+1,end);
        return run<0?end:i+run+1;
    }

    private int index(int color,boolean add){
        int slot=(color*0x9e3779b9)>>>22;
        // Bound collision work even for adversarial input. Zero denotes unused.
        for(int probe=0;probe<16;probe++,slot=(slot+1)&1023){
            int at=slots[slot]-1;
            if(at<0){
                if(!add||size==colors.length)return -1;
                colors[size]=color;
                slots[slot]=size+1;
                return size++;
            }
            if(colors[at]==color)return at;
        }
        return -1;
    }

    void write(DataOutputStream out)throws IOException{
        byte[] rgb=new byte[768],alpha=new byte[256];
        for(int i=0;i<size;i++){
            int c=colors[i];
            rgb[3*i]=(byte)(c>>>16);
            rgb[3*i+1]=(byte)(c>>>8);
            rgb[3*i+2]=(byte)c;
            alpha[i]=(byte)(c>>>24);
        }
        RasterPng.chunk(out,"PLTE",rgb);
        RasterPng.chunk(out,"tRNS",alpha);
    }

    int lookup(int pixel)throws IOException{
        int entry=index(pixel,false);
        if(entry<0)throw new IOException("Image changed during PNG encoding");
        return entry;
    }

    void pack(int[] pixels,int count,byte[] buffer,int offset)throws IOException{
        for(int i=0;i<count;){
            int entry=lookup(pixels[i]);
            int end=next(pixels,i,count);
            Arrays.fill(buffer,offset+i,offset+end,(byte)entry);
            i=end;
        }
    }
}
