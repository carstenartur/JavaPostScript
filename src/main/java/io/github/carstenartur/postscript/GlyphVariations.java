package io.github.carstenartur.postscript;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.nio.charset.StandardCharsets;

/**
 * Bounded OpenType fvar, avar 1.0 and gvar decoder. Coordinates stay in design units.
 *
 * OpenType 1.9.1, Font Variations Overview and the fvar, avar and gvar table specifications.
 * Normalize each user coordinate before applying axis mappings and evaluating tuple deltas.
 */
final class GlyphVariations {
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("invalidfont: variation data");}
    private static final int[] ALL_POINTS=new int[0];
    private static final class Cursor {
        final byte[] bytes;
        int pos,end;
        Cursor(byte[] bytes,int start,int end){
            if(start<0||start>end||end>bytes.length)throw invalid();
            this.bytes=bytes;pos=start;this.end=end;
        }
        int u8(){if(pos>=end)throw invalid();return bytes[pos++]&255;}
        int u16(){return u8()*256+u8();}
        int i32(){return u16()<<16|u16();}
        double fixed(){return i32()/65536.;}
        double normalized(){double n=(short)u16()/16384.;if(n< -1||n>1)throw invalid();return n;}
        double[] tuple(int n){double[] v=new double[n];for(int i=0;i<n;i++)v[i]=normalized();return v;}
        Cursor take(int size){
            if(size<0||size>end-pos)throw invalid();
            pos+=size;return new Cursor(bytes,pos-size,pos);
        }
        int[] points(int count){
            int n=u8();if(n==0)return ALL_POINTS;
            if((n&128)!=0)n=((n&127)<<8)|u8();
            if(n==0||n>count)throw invalid();
            int[] indices=new int[n];int last=0;
            for(int i=0;i<n;){
                int code=u8(),run=(code&127)+1;if(run>n-i)throw invalid();
                while(run-->0){
                    int step=(code&128)==0?u8():u16();
                    if(i!=0&&step==0)throw invalid();
                    last+=step;if(last>=count)throw invalid();indices[i++]=last;
                }
            }
            return indices;
        }
        double[] deltas(int count,int[] indices){
            int n=indices==ALL_POINTS?count:indices.length;
            double[] values=new double[count];
            if(indices!=ALL_POINTS)Arrays.fill(values,Double.NaN);
            for(int i=0;i<n;){
                int code=u8(),run=(code&63)+1;if(run>n-i)throw invalid();
                while(run-->0){
                    values[indices==ALL_POINTS?i:indices[i]]=(code&128)!=0?0:(code&64)!=0?(short)u16():(byte)u8();
                    i++;
                }
            }
            return values;
        }
    }
    private final double[] coords;
    private final int[] offsets;
    private final byte[] data;
    private final int shared,sharedCount;
    GlyphVariations(byte[] fvar,byte[] avar,byte[] gvar,int glyphCount,Map<String,Double> settings){
        this(normalize(fvar,avar,settings),gvar,glyphCount);
    }
    static double[] normalize(byte[] fvar,byte[] avar,Map<String,Double> settings){
        Cursor f=new Cursor(fvar,0,fvar.length);
        if(f.i32()!=0x10000)throw invalid();
        int start=f.u16();f.u16();int axes=f.u16(),stride=f.u16();
        if(axes<1||axes>32||stride<20||start<16)throw invalid();
        double[] coords=new double[axes];var tags=new HashSet<String>();
        f=new Cursor(fvar,start,fvar.length);
        for(int i=0;i<axes;i++){
            Cursor axis=f.take(stride);
            String name=new String(fvar,axis.pos,4,StandardCharsets.ISO_8859_1);axis.i32();
            if(!tags.add(name))throw invalid();
            double min=axis.fixed(),def=axis.fixed(),max=axis.fixed(),v=settings.getOrDefault(name,def);
            if(!Double.isFinite(v)||min>def||def>max||v<min||v>max)throw invalid();
            coords[i]=Double.compare(v,def)==0||v==0&&def==0?0:(v-def)/(v<def?def-min:max-def);
        }
        if(!tags.containsAll(settings.keySet()))throw invalid();
        if(avar!=null)remap(coords,new Cursor(avar,0,avar.length));
        return coords;
    }
    GlyphVariations(double[] normalized,byte[] gvar,int glyphCount){
        coords=normalized.clone();
        int axes=coords.length;
        data=gvar;
        Cursor g=new Cursor(data,0,data.length);
        if(g.i32()!=0x10000||g.u16()!=axes)throw invalid();
        sharedCount=g.u16();shared=g.i32();
        if(sharedCount>4096||shared<0||shared>data.length-2*axes*sharedCount||g.u16()!=glyphCount)throw invalid();
        int flags=g.u16(),base=g.i32();
        if(flags>1||base<20+(glyphCount+1)*(flags==1?4:2)||base>data.length)throw invalid();
        offsets=new int[glyphCount+1];
        for(int i=0;i<=glyphCount;i++){
            int off=flags==1?g.i32():2*g.u16();
            if(off<0||off>data.length-base||i>0&&base+off<offsets[i-1])throw invalid();
            offsets[i]=base+off;
        }
    }
    private static void remap(double[] coords,Cursor a){
        if(a.i32()!=0x10000||a.u16()!=0||a.u16()!=coords.length)throw invalid();
        for(int i=0;i<coords.length;i++){
            int n=a.u16();double x=coords[i],prev=-2,to=-2;boolean zero=false;
            for(int j=0;j<n;j++){
                double v=a.normalized(),w=a.normalized();
                if(v<=prev||w<to||j==0&&(v!=-1||w!=-1))throw invalid();
                if(v==0&&w==0)zero=true;
                if(x>prev&&x<=v)coords[i]=to+(w-to)*(x-prev)/(v-prev);
                prev=v;to=w;
            }
            if(!zero||prev!=1||to!=1)throw invalid();
        }
    }
    private double scalar(Cursor header,int flags){
        int index=flags&4095;
        double[] peak;
        if((flags&0x8000)!=0)peak=header.tuple(coords.length);
        else{
            if(index>=sharedCount)throw invalid();
            peak=new Cursor(data,shared+2*index*coords.length,data.length).tuple(coords.length);
        }
        boolean region=(flags&0x4000)!=0;
        double[] lower=region?header.tuple(coords.length):null,upper=region?header.tuple(coords.length):null;
        double factor=1;
        for(int j=0;j<coords.length;j++){
            double p=peak[j],x=coords[j],lo=region?lower[j]:Math.min(0,p),hi=region?upper[j]:Math.max(0,p);
            if(p==0||Double.compare(x,p)==0||lo>p||p>hi||lo<0&&hi>0)continue;
            if(x<=lo||x>=hi)return 0;
            factor*=x<p?(x-lo)/(p-lo):(hi-x)/(hi-p);
        }
        return factor;
    }
    record Shift(double[] x,double[] y){
        double width(){return x[x.length-3]-x[x.length-4];}
        double height(){return y[y.length-2]-y[y.length-1];}
    }
    Shift shift(int glyph,int[] xs,int[] ys,int[] ends,int[] budget){
        int count=xs.length+4;
        double[] x=new double[count],y=new double[count];
        int start=offsets[glyph],end=offsets[glyph+1];
        if(start==end)return new Shift(x,y);
        Cursor h=new Cursor(data,start,end);
        int flags=h.u16(),n=flags&4095,offset=h.u16();
        if(offset<4||offset>end-start||n>1024||(budget[0]-=n*(count+coords.length))<0)
            throw new IllegalArgumentException("limitcheck: variation tuples");
        h.end=start+offset;
        Cursor payload=new Cursor(data,h.end,end);
        int[] points=(flags&0x8000)!=0?payload.points(count):ALL_POINTS;
        for(int i=0;i<n;i++){
            int size=h.u16(),index=h.u16();double weight=scalar(h,index);
            Cursor tuple=payload.take(size);
            if(weight==0)continue;
            int[] ids=(index&0x2000)!=0?tuple.points(count):points;
            double[] dx=tuple.deltas(count,ids),dy=tuple.deltas(count,ids);
            if(ids!=ALL_POINTS){interpolate(xs,dx,ends);interpolate(ys,dy,ends);}
            for(int j=0;j<count;j++){
                if(!Double.isNaN(dx[j]))x[j]+=dx[j]*weight;
                if(!Double.isNaN(dy[j]))y[j]+=dy[j]*weight;
            }
        }
        return new Shift(x,y);
    }
    // OpenType 1.9.1, gvar. Infer missing deltas along each closed contour,
    // using the original coordinates independently for the x and y axes.
    private static void interpolate(int[] coords,double[] delta,int[] ends){
        int start=0;
        for(int end:ends){
            int first=start;
            while(first<=end&&Double.isNaN(delta[first]))first++;
            if(first<=end){
                int left=first;
                do{
                    int right=left==end?start:left+1;
                    while(Double.isNaN(delta[right]))right=right==end?start:right+1;
                    int a=coords[left]<=coords[right]?left:right,b=a==left?right:left;
                    for(int j=left==end?start:left+1;j!=right;j=j==end?start:j+1){
                        double v=coords[j],lo=coords[a],hi=coords[b];
                        delta[j]=Double.compare(lo,hi)==0?(Double.compare(delta[a],delta[b])==0?delta[a]:0):v<=lo?delta[a]:v>=hi?delta[b]:
                            delta[a]+(delta[b]-delta[a])*(v-lo)/(hi-lo);
                    }
                    left=right;
                }while(left!=first);
            }
            start=end+1;
        }
    }
}
