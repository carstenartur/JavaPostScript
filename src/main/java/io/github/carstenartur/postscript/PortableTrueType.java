package io.github.carstenartur.postscript;
import io.github.carstenartur.document.font.VariationStore;
import io.github.carstenartur.document.font.TrueTypeGrid;
import io.github.carstenartur.document.font.TrueTypeControl;
import io.github.carstenartur.document.font.UnicodeCmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Bounded, AWT-free outline reader for glyf-based TrueType sfnt fonts.
 * Also supports unhinted OpenType CFF1 outlines; unhinted glyf variations use explicit design
 * coordinates.
 *
 * PLRM §5.8.2 defines the Type 42 wrapper. OpenType 1.9.1 specifies the sfnt directory, loca and
 * glyf outline offsets and hmtx and vmtx advances. Collection and variation selection are host
 * extensions.
 */
public final class PortableTrueType implements FontMetricsProvider {
    @Override public boolean supportsStandardFont(String name){return false;}
    @Override public Point advance(String fontName,String text){throw new IllegalArgumentException("unsupported font metrics: "+fontName);}
    @Override public EmbeddedFont embeddedTrueType(byte[] sfnt){return embeddedTrueType(sfnt,0);}
    @Override public EmbeddedFont embeddedTrueType(byte[] sfnt,int face){return new Face(sfnt,face,Map.of());}
    public EmbeddedFont instance(byte[] sfnt,int face,Map<String,Double> axes){return new Face(sfnt,face,axes);}
    record UnicodeFace(EmbeddedFont font,UnicodeCmap cmap){}
    static UnicodeFace unicodeFace(byte[] data){
        return unicodeFace(data,new io.github.carstenartur.document.MemoryBudget(Long.MAX_VALUE));
    }
    static UnicodeFace unicodeFace(byte[] data,io.github.carstenartur.document.MemoryBudget memory){
        var face=new Face(data,0,Map.of());
        if(face.cmap==null)throw invalid();
        try(var temporary=memory.lease()){
            temporary.require(face.cmap.size());
            return new UnicodeFace(face,new UnicodeCmap(face.copy(face.cmap),memory));
        }
    }
    static EmbeddedFont hostFace(byte[] font,int[] indices){
        var face=new Face(font,0,Map.of());
        if(face.cmap==null)throw invalid();
        UnicodeCmap.decodeBytes(face.copy(face.cmap),indices);
        return face;
    }
    private record Table(int offset,int size){}
    private record Vertex(double x,double y,boolean on){}
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("invalidfont: TrueType data");}
    private static final class Face implements EmbeddedFont {
        private final byte[] bytes;
        private final Table glyf,hmtx,loca,vmtx,cmap,cvt,functions,prep;
        private final CffOutline cff;
        private final int units,glyphs,metrics,locationFormat,verticalMetrics;
        private final GlyphVariations variations;
        private final VariationStore horizontal,vertical;
        private byte[] copy(Table t){return java.util.Arrays.copyOfRange(bytes,t.offset,t.offset+t.size);}
        Face(byte[] sfnt,int face,Map<String,Double> axes){
            if(sfnt.length>1_000_000)throw new IllegalArgumentException("limitcheck: sfnt bytes");
            bytes=sfnt;check(0,12,bytes.length);int directory=0;
            if(u32(0)==0x74746366L){
                long version=u32(4),count=u32(8);if((version!=0x10000&&version!=0x20000)||count<1||count>128||face<0||face>=count)throw invalid();
                check(12,(int)count*4,bytes.length);long offset=u32(12+4*face);if(offset>Integer.MAX_VALUE)throw invalid();directory=(int)offset;
            }else if(face!=0)throw invalid();
            check(directory,12,bytes.length);long signature=u32(directory);if(signature!=0x10000&&signature!=0x4f54544fL)throw invalid();
            int number=u16(directory+4);if(number>128)throw invalid();check(directory+12,number*16,bytes.length);
            Map<String,Table> tables=new HashMap<>();
            for(int i=0;i<number;i++){
                int pos=directory+12+16*i;String tag=new String(bytes,pos,4,java.nio.charset.StandardCharsets.ISO_8859_1);
                long offset=u32(pos+8),length=u32(pos+12);
                if(offset>bytes.length||length>bytes.length-offset||tables.put(tag,new Table((int)offset,(int)length))!=null)throw invalid();
            }
            cmap=tables.get("cmap");cvt=tables.get("cvt ");
            functions=tables.getOrDefault("fpgm",new Table(0,0));prep=tables.getOrDefault("prep",new Table(0,0));
            Table head=table(tables,"head",54),maxp=table(tables,"maxp",6),hhea=table(tables,"hhea",36);
            units=u16(head.offset+18);locationFormat=s16(head.offset+50);glyphs=u16(maxp.offset+4);metrics=u16(hhea.offset+34);
            if(units<16||units>16384||glyphs<1||metrics<1||metrics>glyphs||locationFormat<0||locationFormat>1)throw invalid();
            hmtx=table(tables,"hmtx",metrics*4+(glyphs-metrics)*2);
            if(tables.containsKey("vhea")||tables.containsKey("vmtx")){
                Table vhea=table(tables,"vhea",36);verticalMetrics=u16(vhea.offset+34);
                if(verticalMetrics<1||verticalMetrics>glyphs)throw invalid();
                vmtx=table(tables,"vmtx",verticalMetrics*4+(glyphs-verticalMetrics)*2);
            }else {verticalMetrics=0;vmtx=null;}
            boolean cff2=signature==0x4f54544fL&&tables.containsKey("CFF2");
            double[] normalized=new double[0];
            if(!axes.isEmpty()||cff2&&tables.containsKey("fvar")){
                if(signature!=0x10000&&!cff2)throw invalid();
                normalized=GlyphVariations.normalize(copy(table(tables,"fvar",16)),
                        tables.containsKey("avar")?copy(table(tables,"avar",8)):null,axes);
            }
            variations=!axes.isEmpty()&&!cff2?new GlyphVariations(normalized,copy(table(tables,"gvar",20)),glyphs):null;
            horizontal=normalized.length!=0&&tables.containsKey("HVAR")?new VariationStore(copy(table(tables,"HVAR",20)),normalized,true):null;
            vertical=normalized.length!=0&&tables.containsKey("VVAR")?new VariationStore(copy(table(tables,"VVAR",24)),normalized,true):null;
            if(signature==0x4f54544fL){
                Table c=table(tables,cff2?"CFF2":"CFF ",cff2?5:4);
                cff=new CffOutline(bytes,c.offset,c.size,glyphs,units,cff2,normalized);
                glyf=null;loca=null;
            }
            else {cff=null;glyf=table(tables,"glyf",0);loca=table(tables,"loca",(glyphs+1)*(locationFormat==0?2:4));}
        }
        private Table table(Map<String,Table> tables,String name,int min){Table t=tables.get(name);if(t==null||t.size<min)throw invalid();return t;}
        private static void check(int p,int n,int end){if(p<0||n<0||p>end||n>end-p)throw invalid();}
        private int u8(int p){return Byte.toUnsignedInt(bytes[p]);}
        private int u16(int p){return u8(p)*256+u8(p+1);}
        private int s16(int p){return (short)u16(p);}
        private long u32(int p){return ((long)u16(p)<<16)|u16(p+2);}
        private int location(int index){
            long offset=locationFormat==0?2L*u16(loca.offset+2*index):u32(loca.offset+4*index);
            if(offset>glyf.size)throw invalid();return glyf.offset+(int)offset;
        }
        @Override public Glyph glyph(int index,boolean outline){
            if(index<0||index>=glyphs)throw invalid();
            return draw(index,outline,new double[3]);
        }
        private int lastPpem;
        private TrueTypeControl.Prepared prepared;
        private synchronized TrueTypeControl.Prepared controls(int size){
            if(lastPpem!=size){
                prepared=TrueTypeControl.prepare(bytes,cvt.offset,cvt.size/2,size,units,
                        functions.offset,functions.size,prep.offset,prep.size);
                lastPpem=size;
            }
            return prepared;
        }
        @Override public Glyph rasterGlyph(int index,int ppem){
            if(index<0||index>=glyphs)throw invalid();
            if(cvt==null||variations!=null||cff!=null)return glyph(index,true);
            int start=location(index),end=location(index+1);
            if(end-start<10||s16(start)<=0)return glyph(index,true);
            var advance=new Point((double)u16(hmtx.offset+Math.min(index,metrics-1)*4)/units,0);
            var contours=simple(index,s16(start),start+10,end,new int[]{100000},null,ppem);
            var path=new ArrayList<Segment>();
            for(var contour:contours)append(contour,path);
            return new Glyph(advance,path);
        }
        private Glyph draw(int index,boolean outline,double[] adjustments){
            var advance=new Point((double)u16(hmtx.offset+Math.min(index,metrics-1)*4)/units,0);
            if(variations!=null){
                var outlines=read(index,0,new int[]{100000},adjustments);
                advance=new Point(advance.x()+(horizontal==null?adjustments[0]:horizontal.delta(index))/units,0);
                var segments=new ArrayList<Segment>();
                if(outline)for(var contour:outlines)append(contour,segments);
                return new Glyph(advance,segments);
            }
            if(horizontal!=null)advance=new Point(advance.x()+horizontal.delta(index)/units,0);
            if(!outline)return new Glyph(advance,List.of());
            if(cff!=null)return new Glyph(advance,cff.glyph(index,units));
            var contours=read(index,0,new int[]{100000},null);
            var path=new ArrayList<Segment>();
            for(var contour:contours)append(contour,path);
            return new Glyph(advance,path);
        }
        @Override public boolean hasVerticalMetrics(){return vmtx!=null;}
        @Override public Glyph verticalGlyph(int index,boolean outline){
            if(vmtx==null)return glyph(index,outline);
            if(index<0||index>=glyphs)throw invalid();
            double height=u16(vmtx.offset+Math.min(index,verticalMetrics-1)*4)/(double)units;
            var adjustments=new double[3];
            if(!outline&&variations==null&&vertical==null)return new Glyph(new Point(0,-height),List.of());
            var glyph=draw(index,outline,adjustments);
            height+=(vertical==null?adjustments[1]:vertical.delta(index))/units;
            if(!outline)return new Glyph(new Point(0,-height),List.of());
            int bearingOffset=index<verticalMetrics?vmtx.offset+4*index+2:vmtx.offset+4*verticalMetrics+2*(index-verticalMetrics);
            double ymax=0;
            if(cff==null){int start=location(index),end=location(index+1);if(start<end){check(start,10,end);ymax=s16(start+8)/(double)units;}}
            else for(var seg:glyph.path())switch(seg){
                case Move m -> ymax=Math.max(ymax,m.point().y());
                case Line l -> ymax=Math.max(ymax,l.point().y());
                case Curve c -> ymax=Math.max(ymax,Math.max(c.end().y(),Math.max(c.first().y(),c.second().y())));
                case Close ignored -> {}
            }
            double dx=-glyph.advance().x()/2,dy=-ymax-(s16(bearingOffset)+adjustments[2])/units;
            var translated=new ArrayList<Segment>();
            for(var seg:glyph.path())translated.add(switch(seg){
                case Move m -> new Move(new Point(m.point().x()+dx,m.point().y()+dy));
                case Line l -> new Line(new Point(l.point().x()+dx,l.point().y()+dy));
                case Curve c -> new Curve(new Point(c.first().x()+dx,c.first().y()+dy),new Point(c.second().x()+dx,c.second().y()+dy),new Point(c.end().x()+dx,c.end().y()+dy));
                case Close ignored -> seg;
            });
            return new Glyph(new Point(0,-height),translated);
        }
        private GlyphVariations.Shift deltas(int index,int[] xs,int[] ys,int[] ends,int[] budget,double[] adjustments){
            var delta=variations.shift(index,xs,ys,ends,budget);
            if(adjustments!=null){
                adjustments[0]=delta.width();adjustments[1]=delta.height();adjustments[2]=delta.y()[ys.length+2];
            }
            return delta;
        }
        private List<List<Vertex>> read(int index,int depth,int[] budget,double[] adjustments){
            if(index<0||index>=glyphs)throw invalid();
            if(depth>16||--budget[0]<0)throw new IllegalArgumentException("limitcheck: glyph components");
            int p=location(index),end=location(index+1);
            if(p==end){
                if(variations!=null)deltas(index,new int[0],new int[0],new int[0],budget,adjustments);
                return List.of();
            }
            check(p,10,end);int count=s16(p);p+=10;
            if(count>=0)return simple(index,count,p,end,budget,adjustments,0);
            if(count!=-1)throw invalid();
            GlyphVariations.Shift shifts=null;
            int part=0;
            if(variations!=null){
                int q=p,n=0,f;
                do{
                    check(q,4,end);f=u16(q);
                    q+=4+((f&1)!=0?4:2)+((f&8)!=0?2:(f&64)!=0?4:(f&128)!=0?8:0);
                    if(++n>4096)throw invalid();
                }while((f&32)!=0);
                check(q,0,end);
                shifts=deltas(index,new int[n],new int[n],new int[0],budget,adjustments);
            }
            var result=new ArrayList<List<Vertex>>();var parentPoints=new ArrayList<Vertex>();int flags;
            do{
                check(p,4,end);flags=u16(p);int child=u16(p+2);p+=4;
                boolean words=(flags&1)!=0,xy=(flags&2)!=0;int a,b;
                if(words){check(p,4,end);a=xy?s16(p):u16(p);b=xy?s16(p+2):u16(p+2);p+=4;}
                else{check(p,2,end);a=xy?(byte)u8(p):u8(p);b=xy?(byte)u8(p+1):u8(p+1);p+=2;}
                double xx=1,yy=1,xyv=0,yx=0;
                if((flags&8)!=0){check(p,2,end);xx=yy=s16(p)/16384.0;p+=2;}
                else if((flags&64)!=0){check(p,4,end);xx=s16(p)/16384.0;yy=s16(p+2)/16384.0;p+=4;}
                else if((flags&128)!=0){check(p,8,end);xx=s16(p)/16384.0;yx=s16(p+2)/16384.0;xyv=s16(p+4)/16384.0;yy=s16(p+6)/16384.0;p+=8;}
                var childContours=read(child,depth+1,budget,null);var mapped=new ArrayList<List<Vertex>>();var points=new ArrayList<Vertex>();
                for(var contour:childContours){
                    var next=new ArrayList<Vertex>(contour.size());
                    for(var v:contour){var m=new Vertex(xx*v.x+xyv*v.y,yx*v.x+yy*v.y,v.on);next.add(m);points.add(m);}
                    mapped.add(next);
                }
                double dx,dy;
                if(xy){dx=a;dy=b;if((flags&2048)!=0){dx=xx*a+xyv*b;dy=yx*a+yy*b;}if((flags&4)!=0){dx=Math.rint(dx);dy=Math.rint(dy);}}
                else{if(a>=parentPoints.size()||b>=points.size())throw invalid();dx=parentPoints.get(a).x-points.get(b).x;dy=parentPoints.get(a).y-points.get(b).y;}
                if(shifts!=null&&xy){dx+=shifts.x()[part];dy+=shifts.y()[part];}
                part++;
                for(var contour:mapped){
                    var next=new ArrayList<Vertex>(contour.size());
                    for(var v:contour){var m=new Vertex(v.x+dx,v.y+dy,v.on);next.add(m);parentPoints.add(m);}
                    result.add(next);
                }
            }while((flags&32)!=0);
            if((flags&256)!=0){check(p,2,end);check(p+2,u16(p),end);}
            return result;
        }
        private List<List<Vertex>> simple(int index,int count,int p,int end,int[] budget,double[] adjustments,int ppem){
            check(p,count*2+2,end);int[] stops=new int[count];int last=-1;
            for(int i=0;i<count;i++){int stop=u16(p);p+=2;if(stop<=last)throw invalid();stops[i]=last=stop;}
            int n=last+1;if((budget[0]-=n)<0)throw new IllegalArgumentException("limitcheck: glyph points");
            int instructions=u16(p);p+=2;int program=p;check(p,instructions,end);p+=instructions;
            // OpenType 1.9.1, glyf (simple glyphs). Expand flag runs before consuming
            // the two delta streams. All x coordinates precede the y coordinates.
            byte[] flags=new byte[n];
            for(int i=0;i<n;){check(p,1,end);int flag=u8(p++),repeat=1;if((flag&8)!=0){check(p,1,end);repeat+=u8(p++);}if(repeat>n-i)throw invalid();for(int j=0;j<repeat;j++)flags[i++]=(byte)flag;}
            int[] xs=new int[n],ys=new int[n];
            for(int axis=0;axis<2;axis++){
                int total=0,shortBit=axis==0?2:4,same=axis==0?16:32;int[] coords=axis==0?xs:ys;
                for(int i=0;i<n;i++){
                    int flag=flags[i],delta=0;
                    if((flag&shortBit)!=0){check(p,1,end);delta=u8(p++);if((flag&same)==0)delta=-delta;}
                    else if((flag&same)==0){check(p,2,end);delta=s16(p);p+=2;}
                    total+=delta;coords[i]=total;
                }
            }
            var fitted=ppem==0?null:TrueTypeGrid.fit(bytes,program,instructions,controls(ppem),ppem,(double)ppem/units,
                    xs,ys,stops,u16(hmtx.offset+Math.min(index,metrics-1)*4));
            var shift=variations==null?null:deltas(index,xs,ys,stops,budget,adjustments);
            var result=new ArrayList<List<Vertex>>();int start=0;
            for(int stop:stops){var contour=new ArrayList<Vertex>();for(int i=start;i<=stop;i++)contour.add(new Vertex(fitted!=null?fitted.x(i):xs[i]+(shift==null?0:shift.x()[i]),fitted!=null?fitted.y(i):ys[i]+(shift==null?0:shift.y()[i]),(flags[i]&1)!=0));result.add(contour);start=stop+1;}
            return result;
        }
        private static Vertex mid(Vertex a,Vertex b){return new Vertex((a.x+b.x)/2,(a.y+b.y)/2,true);}
        private Point point(Vertex v){return new Point(v.x/units,v.y/units);}
        private void append(List<Vertex> points,List<Segment> path){
            int n=points.size();if(n==0)return;
            Vertex first=points.getFirst(),last=points.getLast(),start=first.on?first:last.on?last:mid(last,first),current=start;
            path.add(new Move(point(start)));int i=first.on?1:0,limit=first.on?n:last.on?n-1:n;
            for(;i<limit;i++){
                Vertex v=points.get(i);
                if(v.on){path.add(new Line(point(v)));current=v;}
                else {
                    Vertex next=i+1<limit?points.get(i+1):start,end=next.on?next:mid(v,next);
                    path.add(new Curve(new Point((current.x+2*v.x)/3/units,(current.y+2*v.y)/3/units),
                        new Point((end.x+2*v.x)/3/units,(end.y+2*v.y)/3/units),point(end)));
                    current=end;if(next.on&&i+1<limit)i++;
                }
            }
            path.add(new Close());
        }
    }
}
