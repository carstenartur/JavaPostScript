package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.*;
import java.awt.image.BufferedImage;
import java.util.List;

/** Bounded continuous-tone DeviceCMYK plate spreading in device pixels, PLRM §6.3. */
final class ProcessTrapping {
    private static final List<String> NAMES=List.of("Cyan","Magenta","Yellow","Black");
    // Nominal process ink densities for this virtual device.
    private static final double[] DENSITY={.61,.76,.16,1.7};
    private final byte[][] ink;
    private final short[] zoneAt;
    private final int plate;
    private final int width;
    private final double scale;
    private final List<TrapZone> zones;
    private final BufferedImage target;
    private long remaining;

    static void apply(Page page,Viewport view,BufferedImage target,String colorant,double scale,
                      long maxPixels,Java2DRenderer rasterizer){
        int plate=NAMES.indexOf(colorant);
        if(plate<0||page.drawings().isEmpty()||page.trapZones().stream().noneMatch(TrapZone::enabled))return;
        // A mixed page needs spot densities, image placement or pre-screen data
        // that are not present in the final process plates.
        for(var mark:page.drawings())
            if(mark.raster()!=null||mark.threshold()!=null||mark.ink().spot()!=null)return;
        new ProcessTrapping(page,view,target,plate,scale,maxPixels,rasterizer).spread();
    }

    private ProcessTrapping(Page page,Viewport view,BufferedImage target,int plate,double scale,
                            long maxPixels,Java2DRenderer rasterizer){
        this.plate=plate;
        this.target=target;
        this.scale=scale;
        zones=page.trapZones();
        width=target.getWidth();
        int n=Math.multiplyExact(width,target.getHeight());
        if(zones.size()>4096||(long)n*zones.size()>Math.max(64_000_000L,4L*n))
            throw new InkPlateRenderer.PlateLimit("limitcheck: trapping masks");
        remaining=Math.max(8_000_000L,24L*n);
        zoneAt=new short[n];
        for(int z=0;z<zones.size();z++){
            var zone=zones.get(z);
            var shape=new Drawing(zone.path(),Paint.FILL,new Color(0,0,0),1,Matrix.identity());
            var mask=rasterizer.render(new Page(List.of(shape)),view);
            short id=zone.enabled()?(short)(z+1):0;
            for(int i=0;i<n;i++)if((mask.getRGB(i%width,i/width)>>>24)>=128)zoneAt[i]=id;
        }
        // Never feed generated coverage back into a later boundary decision.
        ink=new byte[4][n];
        for(int c=0;c<4;c++){
            var image=c==plate?target:new InkPlateRenderer(NAMES.get(c),scale,maxPixels).untrapped(page,view);
            for(int i=0;i<n;i++)ink[c][i]=(byte)~image.getRGB(i%width,i/width);
        }
    }

    private void spread(){
        for(int i=0;i<zoneAt.length;i++){
            if(zoneAt[i]==0)continue;
            if(i%width!=0)boundary(i-1,i,1);
            if(i%width!=width-1)boundary(i+1,i,-1);
            if(i>=width)boundary(i-width,i,width);
            if(i<zoneAt.length-width)boundary(i+width,i,-width);
        }
    }

    private int tint(int channel,int pixel){return ink[channel][pixel]&255;}

    private void boundary(int from,int to,int step){
        int high=tint(plate,from),low=tint(plate,to);
        if(high<=low||zoneAt[from]!=zoneAt[to])return;
        var zone=zones.get(zoneAt[to]-1);
        boolean up=false,down=false,sourceBlack=false,targetBlack=false;
        double difference=0;
        for(int c=0;c<4;c++){
            int a=tint(c,from),b=tint(c,to);
            difference+=DENSITY[c]*(b-a);
            if(DENSITY[c]>=zone.blackDensityLimit()){
                sourceBlack|=a>=255*zone.blackColorLimit();
                targetBlack|=b>=255*zone.blackColorLimit();
            }
            int delta=Math.abs(a-b);
            if(delta>=.05*255&&delta>=Math.min(a,b)*zone.channel(NAMES.get(c)).stepLimit()){
                up|=b>a;
                down|=a>b;
            }
        }
        boolean black=sourceBlack!=targetBlack;
        if(black){
            if(!targetBlack)return;
        }else if(!up||!down||difference<=0)return;
        double points=zone.width()*(black?zone.blackWidth():1);
        int pixels=(int)Math.clamp(Math.round(points*scale),1L,64L);
        int value=255-(int)Math.round(low+(high-low)*zone.channel(NAMES.get(plate)).scaling());
        for(int j=to,k=0;k<pixels&&j>=0&&j<zoneAt.length;j+=step,k++){
            if(--remaining<0)throw new InkPlateRenderer.PlateLimit("limitcheck: trapping work");
            if(zoneAt[j]!=zoneAt[to]||(Math.abs(step)==1&&j/width!=to/width))break;
            if(!sameColor(j,to))break;
            int x=j%width,y=j/width;
            if((target.getRGB(x,y)&255)>value)target.setRGB(x,y,0xff000000|value*0x010101);
        }
    }

    private boolean sameColor(int a,int b){
        for(byte[] channel:ink)if(channel[a]!=channel[b])return false;
        return true;
    }
}
