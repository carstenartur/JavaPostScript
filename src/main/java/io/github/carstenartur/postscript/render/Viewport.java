package io.github.carstenartur.postscript.render;

// PLRM §4.3.1 specifies the default user space. Page limits are supplied by the caller.
/** Explicit page bounds in PostScript points. */
public record Viewport(double x,double y,double width,double height) {
    public Viewport {
        if (!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(width)||!Double.isFinite(height)
                ||width<=0||height<=0||!Double.isFinite(x+width)||!Double.isFinite(y+height))
            throw new IllegalArgumentException("Invalid viewport");
    }
}
