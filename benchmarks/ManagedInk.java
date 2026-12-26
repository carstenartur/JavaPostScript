package io.github.carstenartur.postscript;

import java.util.List;
import java.util.function.IntSupplier;

/** Local decoder-only probe. Run each build in fresh JVMs in ABBA order. */
public final class ManagedInk {
    private ManagedInk(){}
    private static volatile RasterImage result;
    public static void main(String[] args){
        var matrix=new GraphicsModel.Matrix(1,0,0,1,0,0);
        var decoder=new ColorImageDecoder(10000000,10000000,10000000,
                (c,m,y,k)->new GraphicsModel.Color(c*(1-k),m*(1-k),y*(1-k)),()->{});
        for(int i=-100;i<100;i++){
            IntSupplier source=new IntSupplier(){
                private int state=1234;
                @Override public int getAsInt(){state=1664525*state+1013904223;return state>>>24;}
            };
            long start=System.nanoTime();
            result=decoder.decode(4,"DeviceCMYK",null,null,1024,128,16,matrix,matrix,
                    List.of(source),false,new double[]{0,1,0,1,0,1,0,1},null,false);
            long ns=System.nanoTime()-start;
            if(i>=0)System.out.println(ns);
        }
        long hash=0;
        for(int y=0;y<128;y++)for(int x=0;x<1024;x++)for(int c=0;c<3;c++)
            hash=31*hash+result.sample(x,y,c);
        System.err.println(hash);
    }
}
