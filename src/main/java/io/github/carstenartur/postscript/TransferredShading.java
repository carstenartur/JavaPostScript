package io.github.carstenartur.postscript;

/**
 * A contone shading whose final display samples use the selected transfer functions.
 *
 * PLRM §§4.9.3 and 7.3 describe shading evaluation and the later device transfer stage. The
 * preview applies transfer after rasterizing the underlying shading.
 */
public record TransferredShading(Shading base,ToneMapping.Transfer transfer) implements Shading {
    @Override public GraphicsModel.Matrix matrix(){return base.matrix();}
    @Override public String colorSpace(){return "DeviceRGB";}
    @Override public CmykColorTransform transform(){return null;}
    @Override public RasterImage raster(double x,double y,double width,double height,int columns,int rows,long maxPixels){
        var image=base.raster(x,y,width,height,columns,rows,maxPixels);
        if(!base.colorSpace().equals("DeviceGray"))return transfer.raster(image);
        byte[] data=image.samples();for(int at=0;at<data.length;at+=4){if(data[at+3]!=0){byte v=(byte)Math.round(Math.clamp(transfer.gray.value((data[at]&255)/255.),0,1)*255);data[at]=data[at+1]=data[at+2]=v;}}
        return RasterImage.takeOwnership(columns,rows,RasterImage.Format.RGBA8,data,image.imageToPage(),maxPixels);
    }
}
