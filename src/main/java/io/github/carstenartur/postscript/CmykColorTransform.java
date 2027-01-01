package io.github.carstenartur.postscript;

import java.util.Objects;

/**
 * Optional host-provided conversion of normalized DeviceCMYK components into display RGB.
 *
 * PLRM §§4.8.2 and 7.2.4 define the color components and the CMYK to RGB conversion. This hook
 * lets the host choose a calibrated transform.
 */
@FunctionalInterface
public interface CmykColorTransform {
    GraphicsModel.Color toRgb(double cyan,double magenta,double yellow,double black);
    /** ICC bytes for color-preserving PDF output, or an empty array if unavailable. */
    default byte[] profile(){return new byte[0];}
    default boolean hasProfile(){
        byte[] bytes=profile();
        return bytes!=null&&bytes.length!=0;
    }
    static GraphicsModel.Color convert(CmykColorTransform transform,double c,double m,double y,double k){
        var color=Objects.requireNonNull(transform.toRgb(c,m,y,k),"CMYK transform result");
        return new GraphicsModel.Color(component(color.red()),component(color.green()),component(color.blue()));
    }
    private static double component(double value){
        if(!Double.isFinite(value))throw new IllegalArgumentException("invalid CMYK transform result");
        return Math.clamp(value,0,1);
    }
}
