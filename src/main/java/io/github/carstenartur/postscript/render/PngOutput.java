package io.github.carstenartur.postscript.render;

import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.zip.Deflater;
import java.io.RandomAccessFile;
import javax.imageio.stream.FileImageOutputStream;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.IIOImage;

// PNG 2nd edition §§5 and 11 define chunk order. Compression policy is local.
/** Lossless PNG output with explicit compression policy. */
public final class PngOutput {
    public enum Profile { DEFAULT, COMPACT, BALANCED, FAST, UNCOMPRESSED, SPARSE }
    private PngOutput(){}
    private static final boolean VECTOR_PNG=Java2DRenderer.VECTOR_RGB&&Boolean.getBoolean("postscript.vectorPng");
    private static final java.lang.invoke.VarHandle RGBA=java.lang.invoke.MethodHandles
            .byteArrayViewVarHandle(int[].class,java.nio.ByteOrder.BIG_ENDIAN);
    public static void write(BufferedImage image,Path path,Profile profile) throws IOException {
        java.util.Objects.requireNonNull(profile);
        if((profile==Profile.FAST||profile==Profile.SPARSE)&&image.getType()==BufferedImage.TYPE_INT_ARGB && !image.isAlphaPremultiplied()){
            try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(path)))){
                if(profile==Profile.SPARSE&&SparsePng.suitable(image))SparsePng.write(image,out);
                else writeArgb(image,out);
            }
            return;
        }
        if(profile==Profile.DEFAULT){
            if(!ImageIO.write(image,"PNG",path.toFile()))throw new IOException("PNG writer unavailable");
            return;
        }
        var writers=ImageIO.getImageWritersByFormatName("png");
        if(!writers.hasNext())throw new IOException("PNG writer unavailable");
        var writer=writers.next();
        try(var file=new RandomAccessFile(path.toFile(),"rw")){
            file.setLength(0);
            try(var output=new FileImageOutputStream(file)){
                writer.setOutput(output);
                var param=writer.getDefaultWriteParam();
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(switch(profile){
                    case COMPACT -> 0f;
                    case BALANCED -> 0.75f;
                    case FAST, SPARSE -> 0.9f;
                    case UNCOMPRESSED -> 1f;
                    case DEFAULT -> throw new AssertionError();
                });
                writer.write(null,new IIOImage(image,null,null),param);
            }
        }finally{writer.dispose();}
    }

    // Check every pixel before committing the PNG color type. Reject even
    // invisible non-black samples. Scan only the selected rectangle of a view.
    private static boolean blackOnly(BufferedImage image){
        var raster=image.getRaster();
        var data=(java.awt.image.DataBufferInt)raster.getDataBuffer();
        var model=(java.awt.image.SinglePixelPackedSampleModel)raster.getSampleModel();
        int[] pixels=data.getData();
        int start=data.getOffset()+model.getOffset(-raster.getSampleModelTranslateX(),-raster.getSampleModelTranslateY());
        for(int y=0;y<image.getHeight();y++,start+=model.getScanlineStride()){
            int or=0;
            for(int i=start,end=start+image.getWidth();i<end;i++)or|=pixels[i];
            if((or&0xffffff)!=0)return false;
        }
        return true;
    }

    /** Stream one zlib stream across bounded IDAT chunks, independent of image size. */
    private static void writeArgb(BufferedImage image,DataOutputStream out)throws IOException{
        int width=image.getWidth(),height=image.getHeight();
        boolean large=(long)width*height>=262144;
        boolean black=large&&blackOnly(image);
        var palette=large&&!black?PngPalette.find(image):null;
        boolean indexed=black||palette!=null;
        if(palette!=null){
            RasterPng.header(out,width,height,3);
            palette.write(out);
        }else if(black){
            RasterPng.header(out,width,height,3);
            // The palette index is the exact alpha. Every entry has RGB zero,
            // including the fully transparent entry, so hidden color is preserved.
            RasterPng.chunk(out,"PLTE",new byte[768]);
            byte[] alpha=new byte[256];
            for(int i=0;i<256;i++)alpha[i]=(byte)i;
            RasterPng.chunk(out,"tRNS",alpha);
        }else RasterPng.header(out,width,height);
        if(large&&RunPng.write(image,out,indexed,palette)){
            RasterPng.chunk(out,"IEND",new byte[0]);
            return;
        }
        int channels=indexed?1:4;
        int[] pixels=new int[Math.min(width,2048)];
        // Pack several short scanlines per native call, keeping scratch space bounded.
        byte[] rgba=new byte[16384];
        int at=0;
        byte[] compressed=new byte[32768];
        var raster=image.getRaster();
        var deflater=new Deflater(Deflater.BEST_SPEED);
        try{
            int used=0;
            for(int y=0;y<height;y++){
                for(int x=0;x<width;){
                    int count=Math.min(width-x,pixels.length);
                    // The raster accounts for offsets and scanline stride in subimages.
                    raster.getDataElements(x,y,count,1,pixels);
                    if(x==0)rgba[at++]=0; // PNG filter None, once per row
                    if(palette!=null)palette.pack(pixels,count,rgba,at);
                    else if(black){
                        for(int i=0;i<count;i++)rgba[at+i]=(byte)(pixels[i]>>>24);
                    }else pack(pixels,count,rgba,at);
                    at+=channels*count;
                    x+=count;
                    boolean last=x==width&&y==height-1;
                    if(!last&&rgba.length-at>=1+channels*pixels.length)continue;
                    deflater.setInput(rgba,0,at);
                    at=0;
                    if(last)deflater.finish();
                    while (last ? !deflater.finished() : !deflater.needsInput()){
                        used+=deflater.deflate(compressed,used,compressed.length-used);
                        if(used==compressed.length){
                            RasterPng.chunk(out,"IDAT",compressed);
                            used=0;
                        }
                    }
                }
            }
            if(used>0)RasterPng.chunk(out,"IDAT",compressed,used);
        } finally { deflater.end(); }
        RasterPng.chunk(out,"IEND",new byte[0]);
    }
    static void pack(int[] pixels,int count,byte[] rgba,int at){
        int start=VECTOR_PNG&&count>=32?VectorRgb.pack(pixels,count,rgba,at):0;
        for(int i=start;i<count;i++)RGBA.set(rgba,at+4*i,Integer.rotateLeft(pixels[i],8));
    }
}
