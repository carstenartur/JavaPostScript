package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.RasterImage;
import java.io.IOException;
import java.io.OutputStream;

// ISO 32000-1:2008 §§8.9.3 and 8.9.6.2 define sample packing and stencil masks.
/** Packs opaque coverage as one bits, high bit first, padding each scanline. */
final class PdfStencil {
    private PdfStencil(){}
    static void write(RasterImage raster,OutputStream out)throws IOException{
        for(int y=0;y<raster.height();y++){
            int packed=0;
            for(int x=0;x<raster.width();x++){
                int value=raster.sample(x,y,0);
                if(value!=0&&value!=255)throw new IllegalArgumentException("Expected a binary stencil");
                if(value!=0)packed|=128>>(x&7);
                if((x&7)==7){out.write(packed);packed=0;}
            }
            if((raster.width()&7)!=0)out.write(packed);
        }
    }
}
