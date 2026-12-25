package io.github.carstenartur.postscript.render;
import io.github.carstenartur.postscript.FontMetricsProvider;
import io.github.carstenartur.postscript.GraphicsModel.Point;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
/** Optional approximate metrics using installed Java logical fonts, not Adobe AFM. */
public final class Java2DFontMetrics implements FontMetricsProvider {
    private static final FontRenderContext CONTEXT=new FontRenderContext(new AffineTransform(),true,true);
    @Override public Point advance(String name,String text) {
        String family=name.startsWith("Courier")?Font.MONOSPACED:name.startsWith("Helvetica")?Font.SANS_SERIF:
            name.startsWith("Times")||name.startsWith("Palatino")||name.startsWith("Bookman")||name.startsWith("NewCentury")?Font.SERIF:null;
        if(family==null) throw new IllegalArgumentException("unsupported font metrics: "+name);
        int style=(name.contains("Bold")||name.contains("Demi")?Font.BOLD:0)|(name.contains("Italic")||name.contains("Oblique")?Font.ITALIC:0);
        var font=new Font(family,style,1000);
        return new Point(font.getStringBounds(text,CONTEXT).getWidth(),0);
    }
}
