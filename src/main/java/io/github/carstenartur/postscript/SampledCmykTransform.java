package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsModel.Color;

/**
 * Host-sampled device link, RGB triplets in C,M,Y,K order with K varying fastest.
 *
 * PLRM §§4.8.2 and 7.2.4 define the DeviceCMYK components and their display conversion. This
 * host-specific grid uses interpolation between sampled RGB values.
 */
public final class SampledCmykTransform implements CmykColorTransform {
    private final int steps;
    private final byte[] rgb;
    public SampledCmykTransform(int grid,byte[] samples){
        if(grid<2||grid>21||samples.length!=3*grid*grid*grid*grid)
            throw new IllegalArgumentException("Invalid CMYK grid");
        steps=grid-1;
        rgb=samples.clone();
    }
    private double coordinate(double value){
        if(!Double.isFinite(value))throw new IllegalArgumentException("Non-finite CMYK component");
        return Math.clamp(value,0,1)*steps;
    }
    @Override public Color toRgb(double cyan,double magenta,double yellow,double black){
        double c=coordinate(cyan),m=coordinate(magenta),y=coordinate(yellow),k=coordinate(black);
        // Only exact grid nodes may bypass interpolation.
        if(Double.compare(c,(int)c)==0&&Double.compare(m,(int)m)==0&&
                Double.compare(y,(int)y)==0&&Double.compare(k,(int)k)==0){
            int grid=steps+1;
            int offset=3*((((int)c*grid+(int)m)*grid+(int)y)*grid+(int)k);
            return new Color((rgb[offset]&255)/255d,(rgb[offset+1]&255)/255d,(rgb[offset+2]&255)/255d);
        }
        int ci=Math.min((int)c,steps-1),mi=Math.min((int)m,steps-1);
        int yi=Math.min((int)y,steps-1),ki=Math.min((int)k,steps-1);
        c-=ci;m-=mi;y-=yi;k-=ki;
        int n=steps+1;
        double red=0,green=0,blue=0;
        // Visit the same vertices in CMYK order. Skip complete zero-weight
        // faces while preserving the original multiplication and addition order.
        int base=3*(((ci*n+mi)*n+yi)*n+ki);
        for(int dc=0;dc<2;dc++){
            double wc=dc==0?1-c:c;
            if(wc==0)continue;
            for(int dm=0;dm<2;dm++){
                double wm=wc*(dm==0?1-m:m);
                if(wm==0)continue;
                for(int dy=0;dy<2;dy++){
                    double wy=wm*(dy==0?1-y:y);
                    if(wy==0)continue;
                    int at=base+3*n*((dc*n+dm)*n+dy);
                    for(int dk=0;dk<2;dk++,at+=3){
                        double weight=wy*(dk==0?1-k:k);
                        if(weight==0)continue;
                        red+=weight*(rgb[at]&255);
                        green+=weight*(rgb[at+1]&255);
                        blue+=weight*(rgb[at+2]&255);
                    }
                }
            }
        }
        return new Color(red/255,green/255,blue/255);
    }
}
