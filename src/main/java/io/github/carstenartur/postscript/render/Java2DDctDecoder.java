package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.DctDecoder;
import java.io.IOException;
import io.github.carstenartur.document.desktop.Jpeg;

// PLRM §3.13 (DCTDecode) and ITU-T T.81 Annex B. ImageIO decodes the frame.
/** Optional JDK JPEG provider. Grayscale returns samples, RGB returns color-transformed RGB unless raw is requested. */
public final class Java2DDctDecoder implements DctDecoder,io.github.carstenartur.postscript.FaxDecoder {
    @Override public byte[] group4(byte[] data,int width,int height,boolean blackIsOne){
        return Group4Strip.read(data,width,height,blackIsOne);
    }
    @Override public byte[] decode(byte[] jpeg,int width,int height,int components,int colorTransform){
        try { return Jpeg.samples(jpeg,width,height,components,colorTransform); }
        catch(IOException e){throw new IllegalArgumentException("ioerror: JPEG decode",e);}
    }
}
