package io.github.carstenartur.postscript;

import java.util.IdentityHashMap;
import java.util.TreeMap;

import io.github.carstenartur.postscript.GraphicsModel.Point;

/** Job-local Type 4 CIDFont stencils (PLRM 3rd ed. §§5.11.3, 5.11.5 and 8.2). */
final class BitmapFontCache {
    /** A PostScript cache failure, distinct from a hard host memory or execution limit. */
    static final class Full extends IllegalArgumentException {
        private static final long serialVersionUID=1L;
        Full(){super("limitcheck: bitmap font cache");}
    }

    /** Metrics and pixels are private snapshots. Output pages keep their mask after eviction. */
    static final class Glyph {
        private static final int OVERHEAD=128;
        private final double[] metrics;
        private final byte[] mask;
        private final int width,height;

        private Glyph(double[] metrics,byte[] mask,int width,int height){
            this.metrics=metrics;
            this.mask=mask;
            this.width=width;
            this.height=height;
        }
        Point advance(boolean vertical){
            int i=vertical&&metrics.length==10?6:0;
            return new Point(metrics[i],metrics[i+1]);
        }
        Point corner(boolean vertical){
            if(vertical&&metrics.length==10)return new Point(metrics[2]-metrics[8],metrics[3]-metrics[9]);
            return new Point(metrics[2],metrics[3]);
        }
        int width(){return width;}
        int height(){return height;}
        // Interpreter-only immutable mask, shared with the raster renderer.
        byte[] mask(){return mask;}
        int cost(){return OVERHEAD+mask.length;}
    }

    private final IdentityHashMap<Object,TreeMap<Integer,Glyph>> fonts=new IdentityHashMap<>();
    private int bytes,entries;

    int bytes(){return bytes;}
    int entries(){return entries;}
    int fontCount(){return fonts.size();}
    Glyph get(Object font,int cid){
        var glyphs=fonts.get(font);
        return glyphs==null?null:glyphs.get(cid);
    }
    private static int extent(double lower,double upper){
        double size=upper-lower;
        if(size<0||size>Integer.MAX_VALUE||!PsNumbers.integral(size))throw new IllegalArgumentException("rangecheck");
        return (int)size;
    }

    void add(Object font,int cid,double[] metrics,String source,int upper,int maximum,int pixelLimit,Runnable tick){
        int width=extent(metrics[2],metrics[4]),height=extent(metrics[3],metrics[5]);
        long rowBytes=(width+7L)/8;
        if(rowBytes*height!=source.length())throw new IllegalArgumentException("rangecheck");
        long count=(long)width*height;
        if(count>pixelLimit)throw new IllegalArgumentException("limitcheck: bitmap glyph pixels");
        var old=get(font,cid);
        long cost=Glyph.OVERHEAD+count;
        long total=bytes+cost-(old==null?0:old.cost());
        if(cost>upper||total>maximum||old==null&&entries>=GlyphBudget.ENTRY_LIMIT)throw new Full();
        byte[] mask=new byte[(int)count];
        // Bits are most significant first. Padding at the end of each scanline is ignored.
        if(width!=0){
            int at=0;
            for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                tick.run();
                if((source.charAt((int)(y*rowBytes)+(x>>>3))&(128>>>(x&7)))!=0)mask[at]=(byte)255;
                at++;
            }
        }
        var glyph=new Glyph(metrics,mask,width,height);
        fonts.computeIfAbsent(font,k->new TreeMap<>()).put(cid,glyph);
        bytes=(int)total;
        if(old==null)entries++;
    }

    void remove(Object font,int first,int last,Runnable tick){
        var glyphs=fonts.get(font);
        if(glyphs==null)return;
        var range=glyphs.subMap(first,true,last,true);
        int freed=0,n=0;
        for(var glyph:range.values()){
            tick.run();
            freed+=glyph.cost();
            n++;
        }
        range.clear();
        bytes-=freed;
        entries-=n;
        if(glyphs.isEmpty())fonts.remove(font);
    }
    void discard(Object font){
        var glyphs=fonts.remove(font);
        if(glyphs==null)return;
        for(var glyph:glyphs.values())bytes-=glyph.cost();
        entries-=glyphs.size();
    }
}
