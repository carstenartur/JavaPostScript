package io.github.carstenartur.postscript.render;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.PortableTrueType;
import io.github.carstenartur.postscript.PortableJpegDecoder;
import io.github.carstenartur.postscript.PortablePathResolver;
/** AWT-free entry point for Java and JavaScript and Wasm bindings. */
public final class PortableSvg {
    private PortableSvg() {}
    public static String render(String source,int budget,double x,double y,double width,double height) {
        return render(source,budget,x,y,width,height,new PortableTrueType());
    }
    public static String render(String source,int budget,double x,double y,double width,double height,
                                io.github.carstenartur.postscript.FontMetricsProvider fonts) {
        return render(source,budget,x,y,width,height,fonts,null);
    }
    public static String render(String source,int budget,double x,double y,double width,double height,
                                io.github.carstenartur.postscript.FontMetricsProvider fonts,
                                io.github.carstenartur.postscript.CmykColorTransform transform) {
        return render(source,budget,x,y,width,height,fonts,transform,Interpreter.MaskSampling.HONOR_HINT);
    }
    public static String render(String source,int budget,double x,double y,double width,double height,
                                io.github.carstenartur.postscript.FontMetricsProvider fonts,
                                io.github.carstenartur.postscript.CmykColorTransform transform,
                                Interpreter.MaskSampling sampling) {
        var viewport=new Viewport(x,y,width,height);
        return new SvgRenderer().render(new Interpreter(budget,fonts,1000000,budget,budget,new PortableJpegDecoder(),transform,null,new PortablePathResolver(),sampling).renderStreaming(source),viewport);
    }
}
