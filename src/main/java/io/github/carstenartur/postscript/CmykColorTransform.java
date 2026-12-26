package io.github.carstenartur.postscript;

import java.util.Objects;

/** Optional host-provided conversion of normalized DeviceCMYK components into display RGB. */
@FunctionalInterface
public interface CmykColorTransform {
    GraphicsModel.Color toRgb(double cyan,double magenta,double yellow,double black);
    /** Optional immutable ICC bytes for color-preserving PDF output. */
    default byte[] profile(){return null;}
    static GraphicsModel.Color convert(CmykColorTransform transform,double c,double m,double y,double k){
        var color=Objects.requireNonNull(transform.toRgb(c,m,y,k),"CMYK transform result");
        return new GraphicsModel.Color(component(color.red()),component(color.green()),component(color.blue()));
    }
    private static double component(double value){
        if(!Double.isFinite(value))throw new IllegalArgumentException("invalid CMYK transform result");
        return Math.clamp(value,0,1);
    }
}
