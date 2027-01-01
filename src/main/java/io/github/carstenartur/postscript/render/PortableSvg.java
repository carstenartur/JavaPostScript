package io.github.carstenartur.postscript.render;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.LanguageLevel;
import io.github.carstenartur.postscript.VirtualFileSystem;
import io.github.carstenartur.postscript.PortableTrueType;
import io.github.carstenartur.postscript.PortableJpegDecoder;
import io.github.carstenartur.postscript.PortablePathResolver;
// PLRM §§4.3 and 6.1 distinguish the page transform from the host viewport.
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
        return render(source,budget,x,y,width,height,fonts,transform,sampling,LanguageLevel.COMPATIBILITY);
    }
    public static String render(String source,int budget,double x,double y,double width,double height,
                                io.github.carstenartur.postscript.FontMetricsProvider fonts,
                                io.github.carstenartur.postscript.CmykColorTransform transform,
                                Interpreter.MaskSampling sampling,LanguageLevel level) {
        return render(source,budget,x,y,width,height,fonts,transform,sampling,level,null);
    }
    public static String render(String source,int budget,double x,double y,double width,double height,
                                io.github.carstenartur.postscript.FontMetricsProvider fonts,
                                io.github.carstenartur.postscript.CmykColorTransform transform,
                                Interpreter.MaskSampling sampling,LanguageLevel level,VirtualFileSystem files) {
        var viewport=new Viewport(x,y,width,height);
        var vm=new Interpreter(budget,fonts,1000000,budget,budget,new PortableJpegDecoder(),transform,files,
                new PortablePathResolver(),sampling);
        if(level!=LanguageLevel.COMPATIBILITY)vm=vm.withLanguageLevel(level);
        return new SvgRenderer().render(vm.renderStreaming(source),viewport);
    }
}
