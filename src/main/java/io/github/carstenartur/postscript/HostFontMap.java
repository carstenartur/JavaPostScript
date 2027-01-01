package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Explicit host fonts for byte strings. Never consults a filesystem or a network.
 *
 * PLRM §5.3 maps codes to glyph names. The host can resolve the corresponding Unicode values
 * through the OpenType 1.9.1 cmap table. The legacy Symbol fallback is a host policy.
 */
public final class HostFontMap implements FontMetricsProvider,AutoCloseable {
    private final io.github.carstenartur.document.MemoryBudget.Lease storage;
    private long payload;
    private final PortableTrueType portable=new PortableTrueType();
    private final Map<String,Face> faces=new HashMap<>();
    private final class Face {
        final EmbeddedFont font;
        final io.github.carstenartur.document.font.UnicodeCmap cmap;
        final Map<Integer,Glyph> cache=new HashMap<>();
        int segments;
        final Map<Integer,Integer> legacy=new HashMap<>();
        Face(String name,byte[] data,io.github.carstenartur.document.MemoryBudget memory){
            var loaded=PortableTrueType.unicodeFace(data.clone(),memory);
            font=loaded.font();
            cmap=loaded.cmap();
            // Some Symbol faces expose the PostScript byte slots as a Unicode cmap.
            if(name.equals("Symbol") && cmap.glyph('α')==0 && cmap.glyph('a')!=0){
                var encoding=HostGlyphs.symbol();
                for(int i=0;i<encoding.size();i++){
                    String text=HostGlyphs.text(((Interpreter.Name)encoding.get(i)).text());
                    if(text!=null && cmap.glyph(i)!=0)legacy.putIfAbsent(text.codePointAt(0),i);
                }
            }
        }
        Glyph glyph(int code){
            int index=cmap.glyph(legacy.isEmpty()?code:legacy.getOrDefault(code,code));
            Glyph cached=cache.get(index);
            if(cached!=null)return cached;
            var result=font.glyph(index,true);
            long cost=32L+48L*result.path().size();
            if(segments+result.path().size()<=65536 && cache.size()<4096 && storage.resize(payload+cost)){
                payload+=cost;
                segments+=result.path().size();
                cache.put(index,result);
            }
            return result;
        }
    }
    public HostFontMap(Map<String,byte[]> fonts){
        this(fonts,new io.github.carstenartur.document.MemoryBudget(64L<<20));
    }
    public HostFontMap(Map<String,byte[]> fonts,io.github.carstenartur.document.MemoryBudget memory){
        storage=memory.lease();
        try { load(fonts,memory); }
        catch(RuntimeException | Error failure) { close(); throw failure; }
    }
    @Override public void close(){
        for(var face:faces.values())face.cmap.close();
        faces.clear();
        storage.close();
    }
    private void load(Map<String,byte[]> fonts,io.github.carstenartur.document.MemoryBudget memory){
        long total=0;
        if(fonts.size()>35)throw new IllegalArgumentException("limitcheck: font count");
        for(var entry:fonts.entrySet()){
            byte[] data=entry.getValue();
            total+=data.length;
            if(total>8_000_000||data.length>1_000_000)throw new IllegalArgumentException("limitcheck: host font bytes");
            storage.require(total);
            payload=total;
            faces.put(java.util.Objects.requireNonNull(entry.getKey()),new Face(entry.getKey(),data,memory));
        }
    }
    @Override public boolean supportsStandardFont(String name){return faces.containsKey(name);}
    @Override public boolean individualGlyphs(){return true;}
    private Face face(String name){
        var face=faces.get(name);
        if(face==null)throw new IllegalArgumentException("unsupported font metrics: "+name);
        return face;
    }
    @Override public EmbeddedFont embeddedTrueType(byte[] sfnt,int index){return portable.embeddedTrueType(sfnt,index);}
    @Override public EmbeddedFont embeddedTrueType(byte[] sfnt){return portable.embeddedTrueType(sfnt);}
    @Override public Point advance(String name,String text){
        var face=face(name);
        double x=0;
        for(int i=0;i<text.length();i+=Character.charCount(text.codePointAt(i)))x+=face.glyph(text.codePointAt(i)).advance().x();
        return new Point(1000*x,0);
    }
    private static Point place(Point p,double x){return new Point(1000*(p.x()+x),1000*p.y());}
    @Override public List<Segment> outline(String name,String text){
        var face=face(name);
        var path=new ArrayList<Segment>();
        double x=0;
        for(int i=0;i<text.length();i+=Character.charCount(text.codePointAt(i))){
            var glyph=face.glyph(text.codePointAt(i));
            if(path.size()+glyph.path().size()>100000)throw new IllegalArgumentException("limitcheck: host text");
            for(var segment:glyph.path())path.add(switch(segment){
                case Move m -> new Move(place(m.point(),x));
                case Line l -> new Line(place(l.point(),x));
                case Curve c -> new Curve(place(c.first(),x),place(c.second(),x),place(c.end(),x));
                case Close ignored -> segment;
            });
            x+=glyph.advance().x();
        }
        return path;
    }
}

