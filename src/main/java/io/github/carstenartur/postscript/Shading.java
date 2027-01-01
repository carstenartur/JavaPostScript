package io.github.carstenartur.postscript;

/**
 * A renderer-independent shading operation with a bounded analytic raster fallback.
 *
 * PLRM §4.9.3, Table 4.11 defines the common shading dictionary entries. The bounded raster is an
 * output strategy for these shadings.
 */
public sealed interface Shading permits ContinuousShading, MeshShading, PatchShading, TransferredShading {
    GraphicsModel.Matrix matrix();
    String colorSpace();
    CmykColorTransform transform();
    static int channels(String space){return space.equals("DeviceGray")?1:space.equals("DeviceCMYK")?4:3;}
    static void color(byte[] rgba,int at,String space,CmykColorTransform transform,double[] values){
        if(space.equals("DeviceCMYK")){
            var c=transform==null?GraphicsModel.Color.fromCmyk(values[0],values[1],values[2],values[3]):CmykColorTransform.convert(transform,values[0],values[1],values[2],values[3]);
            rgba[at]=sample(c.red());rgba[at+1]=sample(c.green());rgba[at+2]=sample(c.blue());
        }else if(space.equals("DeviceGray"))rgba[at]=rgba[at+1]=rgba[at+2]=sample(values[0]);
        else for(int i=0;i<3;i++)rgba[at+i]=sample(values[i]);
        rgba[at+3]=(byte)255;
    }
    private static byte sample(double v){return (byte)Math.round(Math.clamp(v,0,1)*255);}
    RasterImage raster(double x,double y,double width,double height,int columns,int rows,long maxPixels);
}
