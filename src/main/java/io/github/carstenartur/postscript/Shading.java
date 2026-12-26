package io.github.carstenartur.postscript;

/** A renderer-independent shading operation with a bounded analytic raster fallback. */
public sealed interface Shading permits ContinuousShading, MeshShading {
    GraphicsModel.Matrix matrix();
    String colorSpace();
    RasterImage raster(double x,double y,double width,double height,int columns,int rows,long maxPixels);
}
