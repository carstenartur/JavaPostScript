package io.github.carstenartur.postscript.render;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.PortableTrueType;
import io.github.carstenartur.postscript.PortableJpegDecoder;
import io.github.carstenartur.postscript.PortablePathResolver;
/** AWT-free entry point for Java and future JavaScript bindings. */
public final class PortableSvg {
    private PortableSvg() {}
    public static String render(String source,int budget,double x,double y,double width,double height) {
        return render(source,budget,x,y,width,height,new PortableTrueType());
    }
    public static String render(String source,int budget,double x,double y,double width,double height,
                                io.github.carstenartur.postscript.FontMetricsProvider fonts) {
        var viewport=new Viewport(x,y,width,height);
        return new SvgRenderer().render(new Interpreter(budget,fonts,1000000,budget,budget,new PortableJpegDecoder(),null,null,new PortablePathResolver()).renderStreaming(source),viewport);
    }
}
