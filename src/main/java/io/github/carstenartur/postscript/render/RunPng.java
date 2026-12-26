package io.github.carstenartur.postscript.render;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.image.SinglePixelPackedSampleModel;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

/** DEFLATE for long runs of identical straight ARGB pixels.
 * The first distance repeats the preceding pixel, including across 258-byte
 * match boundaries. A second distance can copy short sequences from the
 * same position in the previous scanline, including the filter byte in
 * the distance but never in the copied data. */
final class RunPng extends PngBitStream {
    private static final int[] WIDTH=new int[286],CODE=new int[286],MATCH=new int[259];
    static {
        // A complete canonical tree. Reserve the shortest code for length
        // 258, followed by frequent zero and opaque channel values.
        Arrays.fill(WIDTH,10);
        WIDTH[285]=1;
        WIDTH[0]=3;
        WIDTH[255]=4;
        Arrays.fill(WIDTH,256,281,9);
        Arrays.fill(WIDTH,281,285,8);
        int next=0;
        for(int bits=1;bits<=10;bits++){
            next<<=1;
            for(int i=0;i<WIDTH.length;i++){
                if(WIDTH[i]==bits)CODE[i]=Integer.reverse(next++)>>>(32-bits);
            }
        }
        // Pack length symbol, extra bits and a zero distance bit together.
        MATCH[258]=2; // symbol 285 and first distance, one bit each
        int length=3;
        for(int i=257;i<=284;i++){
            int extra=Math.max(0,(i-261)/4);
            for(int n=0;n<(1<<extra)&&length<258;n++){
                int bits=CODE[i]|(n<<WIDTH[i]);
                MATCH[length++]=(bits<<8)|(WIDTH[i]+extra+1);
            }
        }
    }

    private long a=1,b;
    private int rowSymbol,rowExtra,rowValue;

    private RunPng(DataOutputStream out){super(out);}

    static boolean write(BufferedImage image,DataOutputStream out,boolean indexed,PngPalette palette)throws IOException{
        int w=image.getWidth(),h=image.getHeight();
        if(w<512||w>65536||(long)w*h<1048576)return false;
        var raster=image.getRaster();
        var model=(SinglePixelPackedSampleModel)raster.getSampleModel();
        var data=(DataBufferInt)raster.getDataBuffer();
        int[] pixels=data.getData();
        int start=data.getOffset()+model.getOffset(-raster.getSampleModelTranslateX(),-raster.getSampleModelTranslateY());
        int stride=model.getScanlineStride();
        // Keep zlib's dictionary for textured images and repeated fine detail.
        int channels=indexed?1:4;
        boolean rows=w*channels+1<=32768;
        int budget=32*w/(rows?(indexed?112:40):(indexed?384:192));
        for(int k=0;k<32;k++){
            int row=start+(int)((2L*k+1)*h/64)*stride;
            for(int i=row;i<row+w;i=PngPalette.next(pixels,i,row+w)){
                if(--budget<0)return false;
            }
        }
        var encoder=new RunPng(out);
        encoder.header(channels,rows?w*channels+1:0);
        for(int y=0;y<h;y++,start+=stride){
            encoder.literal(0); // filter None
            encoder.b+=encoder.a;
            for(int i=start;i<start+w;){
                int end=PngPalette.next(pixels,i,start+w);
                int color=pixels[i];
                if(rows&&y>0&&(end-i)*channels<128&&end<start+w&&pixels[i-stride]==color){
                    int stop=matchEnd(pixels,i,end,start+w,stride,channels);
                    if(stop>i){
                        encoder.copyRow(pixels,i,stop,channels,palette);
                        i=stop;
                        continue;
                    }
                }
                encoder.pixel(color,channels,palette,end-i,true);
                i=end;
            }
            // With width capped at 65536 both Adler sums fit in long per row.
            encoder.a%=65521;
            encoder.b%=65521;
        }
        encoder.literal(256);
        encoder.trailer((int)(encoder.b<<16|encoder.a));
        return true;
    }

    // Copy complete runs only. Comparing ARGB values also checks hidden
    // colors and is equivalent to comparing exact palette entries.
    private static int matchEnd(int[] pixels,int start,int firstEnd,int end,int stride,int channels){
        int limit=start+Math.min(end-start,258/channels);
        int n=Arrays.mismatch(pixels,start,limit,pixels,start-stride,limit-stride);
        int stop=n<0?limit:start+n;
        if(stop<=firstEnd+1||stop-start<4)return start;
        if(stop<end){
            while(stop>firstEnd&&pixels[stop-1]==pixels[stop])stop--;
        }
        return stop>firstEnd&&stop-start>=4?stop:start;
    }

    private void copyRow(int[] pixels,int start,int stop,int channels,PngPalette palette)throws IOException{
        int match=MATCH[(stop-start)*channels];
        int bits=match&255;
        emit((match>>>8)|(1<<(bits-1)),bits);
        emit(rowValue,rowExtra);
        for(int i=start;i<stop;){
            int end=PngPalette.next(pixels,i,stop);
            pixel(pixels[i],channels,palette,end-i,false);
            i=end;
        }
    }

    private void pixel(int color,int channels,PngPalette palette,int count,boolean write)throws IOException{
        int pixel,sum,weighted;
        if(channels==1){
            pixel=palette==null?color>>>24:palette.lookup(color);
            sum=weighted=pixel;
        }else{
            int r=color>>>16&255,g=color>>>8&255,blue=color&255,alpha=color>>>24;
            pixel=Integer.rotateLeft(color,8);
            sum=r+g+blue+alpha;
            weighted=4*r+3*g+2*blue+alpha;
        }
        // Summing the arithmetic progression avoids expanding runs just to
        // checksum them. Each copy contributes another full pixel sum.
        b+=(long)count*(channels*a+weighted)+(long)channels*sum*count*(count-1)/2;
        a+=(long)sum*count;
        if(!write)return;
        for(int shift=8*(channels-1);shift>=0;shift-=8)literal(pixel>>>shift&255);
        int bytes=(count-1)*channels;
        // The 258-byte code and the single distance code are both one zero bit.
        while(bytes>=258*8){emit(0,16);bytes-=258*8;}
        while(bytes>=258){emit(0,2);bytes-=258;}
        if(bytes>=3){
            int match=MATCH[bytes];
            emit(match>>>8,match&255);
        }else{
            // A match can stop one or two bytes short of a pixel boundary.
            if(bytes==2)literal(channels==1?pixel:pixel>>>8&255);
            if(bytes!=0)literal(pixel&255);
        }
    }

    private void header(int channels,int distance)throws IOException{
        // RFC 1951 distance codes after 4 have two symbols per extra-bit width.
        if(distance>0){
            rowExtra=30-Integer.numberOfLeadingZeros(distance-1);
            rowSymbol=2*rowExtra+((distance-1)>>>rowExtra);
            rowValue=(distance-1)&((1<<rowExtra)-1);
        }
        emit(0x0178,16);
        emit(5,3); // final dynamic block
        emit(29,5); // 286 literal/length symbols
        emit(distance==0?channels-1:rowSymbol,5);
        emit(15,4);
        // Code-length alphabet in RFC 1951 order. Symbols 16..18 unused,
        // symbols 0..15 represented by their four-bit canonical codes.
        emit(0,9);
        for(int i=0;i<16;i++)emit(4,3);
        for(int width:WIDTH)emit(Integer.reverse(width)>>>28,4);
        for(int i=1;i<channels;i++)emit(0,4);
        emit(8,4); // bit zero repeats the preceding pixel
        if(distance>0){
            for(int i=channels;i<rowSymbol;i++)emit(0,4);
            emit(8,4); // bit one selects the preceding row
        }
    }

    private void literal(int value)throws IOException{
        emit(CODE[value],WIDTH[value]);
    }
}
