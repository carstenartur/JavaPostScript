package io.github.carstenartur.postscript;

import java.util.function.IntSupplier;
import io.github.carstenartur.postscript.GraphicsModel.Matrix;

/**
 * ImageType 3 stencil with a common, lossless sample grid for separate sources.
 *
 * PLRM §4.10.6, Tables 4.22–4.24 specify InterleaveType and the separate data and mask
 * dictionaries. The shared grid is a renderer choice.
 */
record ExplicitImageMask(int interleave, IntSupplier source, boolean inverted, int width, int height, boolean interpolate) {
    boolean perPixel(){return interleave==1;}
    byte opacity(int sample){return (sample!=0)==inverted?(byte)255:0;}

    void validate(int w,int h,Matrix data,Matrix mask){
        if(w<=0||h<=0||width<=0||height<=0||
                (interleave==1&&(width!=w||height!=h))||interleave==2&&height%h!=0&&h%height!=0||
                !scaled(data.a(),mask.a(),w,width)||!scaled(data.c(),mask.c(),w,width)||
                !scaled(data.e(),mask.e(),w,width)||!scaled(data.b(),mask.b(),h,height)||
                !scaled(data.d(),mask.d(),h,height)||!scaled(data.f(),mask.f(),h,height))
            throw new IllegalArgumentException("rangecheck: mask placement");
    }
    private static boolean scaled(double a,double b,int size,int other){
        double left=a/size,right=b/other;
        return Math.abs(left-right)<=4*Math.max(Math.ulp(left),Math.ulp(right));
    }
    long packedSize(){return perPixel()?0:((width+7L)/8)*height;}
    private static int common(int a,int b,int limit){
        int x=a,y=b;
        while(y!=0){int r=x%y;x=y;y=r;}
        long value=(long)(a/x)*b;
        if(value>limit)throw new IllegalArgumentException("limitcheck: mask grid");
        return (int)value;
    }
    RasterImage combine(byte[] data,int w,int h,Matrix placement,int limit,Runnable tick,byte[] packedRows){
        int cols=common(w,width,limit),rows=common(h,height,limit);
        long pixels=(long)cols*rows;
        if(pixels>limit||pixels>Integer.MAX_VALUE/4)throw new IllegalArgumentException("limitcheck: mask grid");
        int dx=cols/w,dy=rows/h,mx=cols/width,my=rows/height;
        byte[] output=dx==1&&dy==1?data:new byte[(int)pixels*4];
        for(int y=0;y<height;y++) {
            int packed=0;
            for(int x=0;x<width;x++) {
                if((x&7)==0){tick.run();packed=readByte(packedRows,x,y);}
                byte a=opacity(packed&(128>>(x&7)));
                for(int j=y*my;j<(y+1)*my;j++)for(int i=x*mx;i<(x+1)*mx;i++){
                    tick.run();
                    int to=4*(j*cols+i);
                    if(output!=data)System.arraycopy(data,4*((j/dy)*w+i/dx),output,to,3);
                    output[to+3]=a;
                }
            }
        }
        Matrix transform=placement.concat(new Matrix(1d/dx,0,0,1d/dy,0,0));
        return RasterImage.takeOwnership(cols,rows,RasterImage.Format.RGBA8,output,transform,limit);
    }
    int readByte(byte[] rows,int x,int y){
        return rows==null?source.getAsInt():rows[y*((width+7)/8)+x/8]&255;
    }
    void readRows(byte[] rows,int row,int dataHeight,IntSupplier data,Runnable tick){
        // A coarse mask row precedes the first row in its data group.
        int repeat=Math.max(1,dataHeight/height);
        if(row%repeat!=0)return;
        int length=rows.length/Math.min(height,dataHeight);
        int start=(row/repeat)*length;
        for(int i=0;i<length;i++){
            tick.run();
            rows[start+i]=(byte)data.getAsInt();
        }
    }
}
