package io.github.carstenartur.postscript.render;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.PortableTrueType;
import io.github.carstenartur.postscript.PortableJpegDecoder;
import io.github.carstenartur.postscript.ConvexClipPathResolver;
/** AWT-free entry point for Java and future JavaScript bindings. */
public final class PortableSvg {
    private PortableSvg() {}
    public static String render(String source,int budget,double x,double y,double width,double height) {
        var viewport=new Viewport(x,y,width,height);
        return new SvgRenderer().render(new Interpreter(budget,new PortableTrueType(),1000000,budget,budget,new PortableJpegDecoder(),null,null,new ConvexClipPathResolver()).renderStreaming(source),viewport);
    }
}
