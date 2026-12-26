package io.github.carstenartur.postscript.render;

import java.awt.image.BufferedImage;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.Adler32;

/** RFC 1950/1951 stream for flat graphics. One fixed-code block, only distance 4
 * matches, no dictionary search. Keep the same unfiltered RGBA rows as FAST. */
final class SparsePng {
    private final DataOutputStream out;
    private final byte[] buffer=new byte[32768];
    private int used,bits,pending;
    private static final int[] LENGTH=new int[65];
    static {
        // RFC 1951 section 3.2.5. Prepack length, extra bits and distance for
        // each whole-pixel match (4..256 bytes). Low byte stores bit count.
        int base=3;
        for(int code=257;code<=284;code++){
            int extra=Math.max(0,(code-261)/4);
            int width=code<280?7:8;
            int prefix=Integer.reverse(code<280?code-256:code-280+192)>>>(32-width);
            for(int i=0;i<(1<<extra);i++,base++){
                if(base%4==0){
                    int value=prefix|(i<<width)|(24<<(width+extra));
                    LENGTH[base/4]=(value<<8)|(width+extra+5);
                }
            }
        }
    }

    private SparsePng(DataOutputStream out){this.out=out;}

    static boolean suitable(BufferedImage image){
        int w=image.getWidth(),h=image.getHeight();
        if(w<64||(long)w*h<65536)return false;
        int n=Math.min(w,512),changes=0;
        int[] row=new int[n];
        for(int i=0;i<16;i++){
            int y=(int)((2L*i+1)*h/32);
            image.getRaster().getDataElements((w-n)/2,y,n,1,row);
            for(int j=1;j<n;j++)if(row[j]!=row[j-1])changes++;
        }
        return changes<=n*2;
    }

    static void write(BufferedImage image,DataOutputStream out)throws IOException{
        RasterPng.header(out,image.getWidth(),image.getHeight());
        new SparsePng(out).encode(image);
        RasterPng.chunk(out,"IEND",new byte[0]);
    }

    private void encode(BufferedImage image)throws IOException{
        emit(0x0178,16); // zlib header, low byte first
        emit(3,3); // final, fixed Huffman
        var adler=new Adler32();
        int[] pixels=new int[Math.min(image.getWidth(),4096)];
        byte[] bytes=new byte[4*pixels.length];
        for(int y=0;y<image.getHeight();y++){
            literal(0);
            adler.update(0);
            for(int x=0;x<image.getWidth();){
                int n=Math.min(pixels.length,image.getWidth()-x);
                image.getRaster().getDataElements(x,y,n,1,pixels);
                PngOutput.pack(pixels,n,bytes,0);
                adler.update(bytes,0,n*4);
                runs(pixels,n,bytes);
                x+=n;
            }
        }
        emit(0,7); // end of block
        if(bits!=0)emit(0,8-bits);
        for(int shift=24;shift>=0;shift-=8)emit((int)(adler.getValue()>>>shift)&255,8);
        if(used>0)RasterPng.chunk(out,"IDAT",buffer,used);
    }

    private void runs(int[] pixels,int n,byte[] bytes)throws IOException{
        for(int i=0;i<n;){
            int offset=4*i;
            for(int j=0;j<4;j++)literal(bytes[offset+j]&255);
            int first=i++;
            if(i==n||pixels[i]!=pixels[first])continue;
            int length=Arrays.mismatch(pixels,first,n-1,pixels,i,n);
            if(length<0)length=n-i;
            i+=length;
            while(length>0){
                int chunk=Math.min(64,length);
                int pair=LENGTH[chunk];
                emit(pair>>>8,pair&255);
                length-=chunk;
            }
        }
    }

    private void literal(int value)throws IOException{
        if(value<144)emit(Integer.reverse(value+48)>>>24,8);
        else emit(Integer.reverse(value+256)>>>23,9);
    }

    private void emit(int value,int width)throws IOException{
        pending|=value<<bits;
        bits+=width;
        while(bits>=8){
            buffer[used++]=(byte)pending;
            if(used==buffer.length){
                RasterPng.chunk(out,"IDAT",buffer);
                used=0;
            }
            pending>>>=8;
            bits-=8;
        }
    }
}
