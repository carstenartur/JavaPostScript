package io.github.carstenartur.postscript;

/**
 * PLRM §3.13.3 describes DCTDecode and CCITTFaxDecode. The document-core adapters handle JPEG
 * (ITU-T T.81) and Group 4 (ITU-T T.6) within the host memory budget.
 */
public final class PortableJpegDecoder implements DctDecoder, FaxDecoder {
    private final io.github.carstenartur.document.MemoryBudget memory;
    private final io.github.carstenartur.document.raster.PortableJpegDecoder decoder;
    public PortableJpegDecoder(){this(new io.github.carstenartur.document.MemoryBudget(24L<<20));}
    public PortableJpegDecoder(io.github.carstenartur.document.MemoryBudget memory){
        this.memory=memory;
        decoder=new io.github.carstenartur.document.raster.PortableJpegDecoder(memory);
    }

    @Override public byte[] group4(byte[] data,int width,int height,boolean blackIsOne) {
        var fax = new io.github.carstenartur.document.raster.FaxDecoder(
                io.github.carstenartur.document.raster.FaxDecoder.Mode.GROUP4,memory);
        try {
            int[] pixels=fax.decode(data,width,height,1_000_000);
            int stride=(width+7)/8;
            var packed=new byte[stride*height];
            for(int y=0;y<height;y++)for(int x=0;x<width;x++)
                if ((pixels[y*width+x]==0xff000000)==blackIsOne)
                    packed[y*stride+x/8]|=(byte)(128>>(x%8));
            return packed;
        } catch(java.io.IOException e) {
            throw new IllegalArgumentException("ioerror: malformed fax",e);
        }
    }

    @Override public byte[] decode(byte[] jpeg,int width,int height,int components,int colorTransform) {
        if(components==2)return TwoComponentJpeg.decode(jpeg,width,height,colorTransform,memory);
        return decoder.decode(jpeg,width,height,components,colorTransform);
    }
}
