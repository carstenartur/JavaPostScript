package io.github.carstenartur.postscript.render;
import io.github.carstenartur.postscript.FontMetricsProvider;
import io.github.carstenartur.postscript.GraphicsModel.Point;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
// PLRM Appendix E describes common font sets. The face aliases here are host choices.
/** Prefer installed Base 35 faces. Logical fonts approximate missing families. */
public final class Java2DFontMetrics implements FontMetricsProvider {
    private final boolean separate;
    public Java2DFontMetrics(){this(false);}
    public Java2DFontMetrics(boolean individualGlyphs){separate=individualGlyphs;}
    @Override public boolean individualGlyphs(){return separate;}
    private static final FontRenderContext CONTEXT=new FontRenderContext(new AffineTransform(),true,true);
    private record Key(String name,String text){}
    private final java.util.Map<Key,java.util.List<io.github.carstenartur.postscript.GraphicsModel.Segment>> outlines=new java.util.LinkedHashMap<>();
    private int cachedSegments;
    // Three logical families, four styles. Never retain caller-supplied names.
    private static final java.util.concurrent.atomic.AtomicReferenceArray<Font> FONTS=
            new java.util.concurrent.atomic.AtomicReferenceArray<>(12);
    private static final java.util.concurrent.ConcurrentMap<String,Font> FACES=new java.util.concurrent.ConcurrentHashMap<>();
    private static Font font(String name) {
        String base=name.endsWith("-ISOLatin1")?name.substring(0,name.length()-"-ISOLatin1".length()):name;
        int split=base.indexOf('-');
        String family=split<0?base:base.substring(0,split);
        String style=(base.contains("Bold")?" Bold":"")+(base.contains("Italic")||base.contains("Oblique")?" Italic":"");
        String face=switch(family){
            case "Times" -> "Nimbus Roman"+(style.isEmpty()?" Regular":style);
            case "Helvetica" -> base.contains("Narrow")?"Nimbus Sans Narrow"+style.replace("Italic","Oblique"):"Nimbus Sans"+style;
            case "Courier" -> "Nimbus Mono PS"+(style.isEmpty()?" Regular":style);
            case "Symbol" -> "Standard Symbols PS";
            case "ZapfDingbats" -> "D050000L";
            case "ZapfChancery" -> "Z003 Medium Italic";
            case "AvantGarde" -> "URW Gothic "+(base.contains("Demi")?"Demi":"Book")+(base.contains("Oblique")?" Oblique":"");
            case "Bookman" -> "URW Bookman "+(base.contains("Demi")?"Demi":"Light")+(base.contains("Italic")?" Italic":"");
            case "NewCenturySchlbk" -> "C059"+(style.isEmpty()?" Roman":style);
            case "Palatino" -> "P052"+(style.isEmpty()?" Roman":style);
            default -> null;
        };
        if(face!=null){
            Font physical=FACES.computeIfAbsent(face,k->new Font(k,Font.PLAIN,1000));
            if(!physical.getFamily(java.util.Locale.ROOT).equals(Font.DIALOG))return physical;
        }
        if(family.equals("Symbol")||family.equals("ZapfDingbats")||family.equals("ZapfChancery"))return new Font(Font.SERIF,Font.PLAIN,1000);
        return logicalFont(name);
    }
    private static Font logicalFont(String name) {
        String family=name.startsWith("Courier")?Font.MONOSPACED:(name.startsWith("Helvetica")||name.startsWith("AvantGarde"))?Font.SANS_SERIF:
            name.startsWith("Times")||name.startsWith("Palatino")||name.startsWith("Bookman")||name.startsWith("NewCentury")?Font.SERIF:null;
        if(family==null) throw new IllegalArgumentException("unsupported font metrics: "+name);
        int style=(name.contains("Bold")||name.contains("Demi")?Font.BOLD:0)|(name.contains("Italic")||name.contains("Oblique")?Font.ITALIC:0);
        int slot=(family.equals(Font.MONOSPACED)?0:family.equals(Font.SANS_SERIF)?4:8)+style;
        Font cached=FONTS.get(slot);
        if(cached!=null)return cached;
        FONTS.compareAndSet(slot,null,new Font(family,style,1000));
        return FONTS.get(slot);
    }
    // Some Symbol faces expose the assembly pieces and the two styles
    // of legal marks only at Adobe's private-use positions. Preserve
    // semantic Unicode for extraction and for faces without those slots.
    @Override public String glyphText(String name,String glyph,String unicode){
        if(!"Symbol".equals(name))return unicode;
        int code=switch(glyph){
            case "copyrightserif" -> 0xf6d9;
            case "registerserif" -> 0xf6da;
            case "trademarkserif" -> 0xf6db;
            case "registersans" -> 0xf8e8;
            case "copyrightsans" -> 0xf8e9;
            case "trademarksans" -> 0xf8ea;
            default -> {
                int index="⎛⎜⎝⎡⎢⎣⎧⎨⎩⎪⎮⎞⎟⎠⎤⎥⎦⎫⎬⎭".indexOf(unicode);
                yield index<0?-1:0xf8eb+index;
            }
        };
        return code>=0&&canDisplay(name,code)?Character.toString((char)code):unicode;
    }
    /** Check the resolved face before accepting a possible missing-glyph outline. */
    public boolean canDisplay(String name,int codePoint){
        return font(name).canDisplay(codePoint);
    }
    @Override public Point advance(String name,String text) {
        return new Point(font(name).getStringBounds(text,CONTEXT).getWidth(),0);
    }
    @Override public synchronized java.util.List<io.github.carstenartur.postscript.GraphicsModel.Segment> outline(String name,String text) {
        if(name.length()>128||text.length()>256)return computeOutline(name,text);
        var key=new Key(name,text);
        var cached=outlines.get(key);
        if(cached!=null)return cached;
        var result=computeOutline(name,text);
        if(result.size()<=16384){
            while(!outlines.isEmpty()&&(outlines.size()>=256||cachedSegments+result.size()>16384)){
                var iterator=outlines.values().iterator();
                cachedSegments-=iterator.next().size();
                iterator.remove();
            }
            outlines.put(key,result);
            cachedSegments+=result.size();
        }
        return result;
    }
    @Override public EmbeddedFont embeddedTrueType(byte[] sfnt){return embeddedTrueType(sfnt,0);}
    @Override public EmbeddedFont embeddedTrueType(byte[] sfnt,int face){
        final Font embedded;
        try{
            if(sfnt.length>1_000_000||face<0||face>=128)throw new IllegalArgumentException("limitcheck: embedded font face");
            var faces=Font.createFonts(new java.io.ByteArrayInputStream(sfnt));if(face>=faces.length||faces.length>128)throw new IllegalArgumentException("invalidfont: collection face");
            embedded=faces[face].deriveFont(1f);
        }
        catch(java.io.IOException|java.awt.FontFormatException ex){
            // Type 42 subsets may omit the name and cmap tables required by AWT.
            return new io.github.carstenartur.postscript.PortableTrueType().embeddedTrueType(sfnt,face);
        }
        return new EmbeddedFont(){
            private EmbeddedFont portable;
            private EmbeddedFont portableFace(){
                if(portable==null)portable=new io.github.carstenartur.postscript.PortableTrueType().embeddedTrueType(sfnt,face);
                return portable;
            }
            @Override public boolean hasVerticalMetrics(){return portableFace().hasVerticalMetrics();}
            @Override public Glyph verticalGlyph(int index,boolean outline){
                var faceMetrics=portableFace();
                return faceMetrics.hasVerticalMetrics()?faceMetrics.verticalGlyph(index,outline):glyph(index,outline);
            }
            @Override public Glyph glyph(int index,boolean outline){
            if(index<0||index>=embedded.getNumGlyphs())throw new IllegalArgumentException("invalidfont: glyph index");
            var vector=embedded.createGlyphVector(CONTEXT,new int[]{index});var metrics=vector.getGlyphMetrics(0);
            return new Glyph(new Point(metrics.getAdvanceX(),-metrics.getAdvanceY()),outline?convertOutline(vector.getGlyphOutline(0).getPathIterator(null)):java.util.List.of());
            }
        };
    }
    private static java.util.List<io.github.carstenartur.postscript.GraphicsModel.Segment> computeOutline(String name,String text) {
        return convertOutline(font(name).createGlyphVector(CONTEXT,text).getOutline().getPathIterator(null));
    }
    private static java.util.List<io.github.carstenartur.postscript.GraphicsModel.Segment> convertOutline(java.awt.geom.PathIterator it) {
        var result=new java.util.ArrayList<io.github.carstenartur.postscript.GraphicsModel.Segment>();
        double[] p=new double[6];double x=0,y=0;
        while(!it.isDone()) {
            switch(it.currentSegment(p)) {
                case java.awt.geom.PathIterator.SEG_MOVETO -> {x=p[0];y=-p[1];result.add(new io.github.carstenartur.postscript.GraphicsModel.Move(new Point(x,y)));}
                case java.awt.geom.PathIterator.SEG_LINETO -> {x=p[0];y=-p[1];result.add(new io.github.carstenartur.postscript.GraphicsModel.Line(new Point(x,y)));}
                case java.awt.geom.PathIterator.SEG_QUADTO -> {
                    double a=p[0],b=-p[1],u=p[2],v=-p[3];
                    result.add(new io.github.carstenartur.postscript.GraphicsModel.Curve(new Point(x+2*(a-x)/3,y+2*(b-y)/3),new Point(u+2*(a-u)/3,v+2*(b-v)/3),new Point(u,v)));x=u;y=v;
                }
                case java.awt.geom.PathIterator.SEG_CUBICTO -> {x=p[4];y=-p[5];result.add(new io.github.carstenartur.postscript.GraphicsModel.Curve(new Point(p[0],-p[1]),new Point(p[2],-p[3]),new Point(x,y)));}
                case java.awt.geom.PathIterator.SEG_CLOSE -> result.add(new io.github.carstenartur.postscript.GraphicsModel.Close());
                default -> throw new IllegalArgumentException("invalid outline");
            }
            it.next();
        }
        return java.util.List.copyOf(result);
    }
}
