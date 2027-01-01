package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsModel.Matrix;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/**
 * Job-local Type 3 masks. Translation, color and clip are supplied on replay.
 *
 * PLRM §§5.5 and 5.7 describe reuse of glyphs painted by Type 3 builders. Section 8.2
 * (setcachedevice and setcachedevice2) specifies displacement and bounds.
 */
final class Type3GlyphCache {
    record Key(Object code,Matrix scale,Matrix font,boolean vertical){
        static Key of(Object code,Matrix ctm,Matrix font,boolean vertical){
            return new Key(code,new Matrix(ctm.a(),ctm.b(),ctm.c(),ctm.d(),0,0),font,vertical);
        }
    }

    record Stencil(RasterImage mask,double x,double y){}

    static final class Metrics {
        double x,y;
        boolean defined,cacheDevice;
        private double pixels;

        void width(double wx,double wy){
            if(defined)throw new IllegalArgumentException("undefined");
            x=wx;
            y=wy;
            defined=true;
        }

        void bounds(Matrix m,double left,double bottom,double right,double top){
            cacheDevice=true;
            double w=right-left,h=top-bottom;
            // Conservative device bounds, including rotation and shear.
            pixels=w<0||h<0?Double.POSITIVE_INFINITY:
                    Math.ceil(Math.abs(m.a())*w+Math.abs(m.c())*h)
                    *Math.ceil(Math.abs(m.b())*w+Math.abs(m.d())*h);
        }
    }

    private final Map<Object,Map<Key,Stencil>> fonts=new IdentityHashMap<>();
    static final int MATRIX_LIMIT=200;
    private final Map<Object,Set<Matrix>> transforms=new IdentityHashMap<>();
    private int bytes,entries,matrices;

    int bytes(){return bytes;}
    int entries(){return entries;}
    int matrices(){return matrices;}

    Stencil find(Object font,Key key){
        var entries=fonts.get(font);
        return entries==null?null:entries.get(key);
    }

    void store(Object font,Key key,Metrics metrics,RasterImage mask,GlyphBudget budget){
        long size=192L+(long)mask.width()*mask.height();
        long available=Math.min(budget.upper,Math.min(1_000_000-bytes,budget.max-budget.bytes));
        if(!(metrics.pixels<=available)||size>available)return;
        var scales=transforms.get(font);
        boolean newMatrix=scales==null||!scales.contains(key.scale());
        if(newMatrix&&matrices>=MATRIX_LIMIT)return;
        if(!budget.reserveBytes(size))return;
        if(newMatrix){
            transforms.computeIfAbsent(font,k->new HashSet<>()).add(key.scale());
            matrices++;
        }
        entries++;
        fonts.computeIfAbsent(font,k->new HashMap<>()).put(key,new Stencil(mask,metrics.x,metrics.y));
        bytes+=(int)size;
    }

    void trim(int available,int slots){
        if(bytes>available||entries>slots)clear();
    }

    void clear(){
        fonts.clear();
        transforms.clear();
        bytes=entries=matrices=0;
    }
}
