package io.github.carstenartur.postscript;

public final class PortableJpegDecoder implements DctDecoder, FaxDecoder {
    private final io.github.carstenartur.document.raster.PortableJpegDecoder decoder =
            new io.github.carstenartur.document.raster.PortableJpegDecoder();

    @Override public byte[] group4(byte[] data,int width,int height,boolean blackIsOne) {
        var fax = new io.github.carstenartur.document.raster.FaxDecoder(
                io.github.carstenartur.document.raster.FaxDecoder.Mode.GROUP4);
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
        return decoder.decode(jpeg,width,height,components,colorTransform);
    }
}
