package io.github.carstenartur.postscript;
import io.github.carstenartur.postscript.render.PngOutput;
import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PngOutputTest {
    @TempDir Path directory;
    @Test void overwriteTruncatesLargerFile() throws Exception {
        var image=new BufferedImage(1,1,BufferedImage.TYPE_INT_ARGB);
        for(var profile:PngOutput.Profile.values()){
            Path path=directory.resolve(profile+"-overwrite.png");
            java.nio.file.Files.write(path,new byte[100_000]);
            PngOutput.write(image,path,profile);
            assertTrue(java.nio.file.Files.size(path)<1000,profile.name());
            assertEquals(1,ImageIO.read(path.toFile()).getWidth());
        }
    }
    @Test void allProfilesPreserveAlphaAndColor() throws Exception {
        var image=new BufferedImage(3,2,BufferedImage.TYPE_INT_ARGB);
        int[] pixels={0xff123456,0x80123456,0x00123456,0xffffffff,0xff000000,0x01020304};
        image.setRGB(0,0,3,2,pixels,0,3);
        for(var profile:PngOutput.Profile.values()){
            Path path=directory.resolve(profile+".png");
            PngOutput.write(image,path,profile);
            var decoded=ImageIO.read(path.toFile());
            assertEquals(3,decoded.getWidth());
            assertEquals(2,decoded.getHeight());
            assertArrayEquals(pixels,decoded.getRGB(0,0,3,2,null,0,3),profile.name());
        }
    }

    @Test void fastHandlesOffsetsStrideAndBlockBoundaries() throws Exception {
        var random = new Random(73);
        for (int width : new int[]{1, 2048, 2049, 4097}) {
            var parent = new BufferedImage(width + 17, 15, BufferedImage.TYPE_INT_ARGB);
            var view = parent.getSubimage(7, 3, width, 10);
            int[] pixels = random.ints(width * 10).toArray();
            view.setRGB(0, 0, width, 10, pixels, 0, width);
            Path path = directory.resolve(width + ".png");
            PngOutput.write(view, path, PngOutput.Profile.FAST);
            var decoded = ImageIO.read(path.toFile());
            assertArrayEquals(pixels, decoded.getRGB(0, 0, width, 10, null, 0, width));
            if (width == 4097) checkChunks(path);
        }
    }

    @Test void longRunsDecodeExactlyAcrossLengthAndChunkBoundaries() throws Exception {
        int w=4097,h=260;
        int[] pixels=new int[w*h];
        var view=new BufferedImage(w+7,h+5,BufferedImage.TYPE_INT_ARGB).getSubimage(3,2,w,h);
        for(int channels:new int[]{1,4}){
            // Mix 258-byte matches, short tails and all literal values. Leave
            // the sampled rows flat so this exercises the run encoder.
            for(int y=0;y<h;y++){
                int color=channels==4?Integer.rotateLeft(0x01234567*y,7):(y&255)<<24|0x004321ab;
                java.util.Arrays.fill(pixels,y*w,y*w+1+y,color);
                java.util.Arrays.fill(pixels,y*w+1+y,(y+1)*w,channels==4?0x00123456:0x004321ab);
            }
            if(channels==4){
                var random=new Random(136);
                for(int y=0;y<128;y+=8){
                    for(int i=0;i<w;i++)pixels[y*w+i]=random.nextInt();
                }
            }
            view.setRGB(0,0,w,h,pixels,0,w);
            var file=directory.resolve("runs-"+channels+".png");
            PngOutput.write(view,file,PngOutput.Profile.FAST);
            var bytes=Files.readAllBytes(file);
            assertEquals(channels==1?3:6,bytes[25]);
            int chunk=8;
            while(!"IDAT".equals(new String(bytes,chunk+4,4,StandardCharsets.US_ASCII))){
                chunk+=12+java.nio.ByteBuffer.wrap(bytes,chunk,4).getInt();
            }
            assertEquals(5,bytes[chunk+10]&7);
            assertArrayEquals(pixels,ImageIO.read(file.toFile()).getRGB(0,0,w,h,null,0,w));
            if(channels==4)checkChunks(file);
        }
    }

    @Test void repeatedRowsRespectTheDeflateWindowAndMaximumLength() throws Exception {
        for(int width:new int[]{8191,8192,32767,32768}){
            boolean indexed=width>8192;
            int height=1_048_576/width+1;
            var view=new BufferedImage(width+11,height+2,BufferedImage.TYPE_INT_ARGB)
                    .getSubimage(5,1,width,height);
            int[] row=new int[width];
            int interval=indexed?86:16;
            // The first three indexed runs give an exact 258-byte match.
            // RGBA rows stop at 64 whole pixels. Preserve transparent RGB.
            for(int x=0;x<interval*4;x++)row[x]=0x123400+x/interval;
            for(int y=0;y<height;y++){
                row[interval*4]=y%2==0?0xff00ff00:0x80123456;
                view.setRGB(0,y,width,1,row,0,width);
            }
            if(!indexed)for(int x=0;x<300;x++)view.setRGB(width-x-1,0,0x77000000+x);
            Path file=directory.resolve("row-"+width+".png");
            PngOutput.write(view,file,PngOutput.Profile.FAST);
            assertEquals(indexed?3:6,Files.readAllBytes(file)[25]);
            var decoded=ImageIO.read(file.toFile());
            for(int y=0;y<height;y++){
                assertArrayEquals(view.getRGB(0,y,width,1,null,0,width),
                        decoded.getRGB(0,y,width,1,null,0,width));
            }
        }
    }

    @Test void exactPaletteHandlesRunsStrideAndHiddenColors() throws Exception {
        int w=4099,h=66;
        var parent=new BufferedImage(w+7,h+5,BufferedImage.TYPE_INT_ARGB);
        var view=parent.getSubimage(3,2,w,h);
        int[] pixels=new int[w*h];
        for(int i=0;i<256;i++)pixels[i]=i<<24|0x123456;
        java.util.Arrays.fill(pixels,256,w*h,0x00123456);
        var path=directory.resolve("palette.png");
        for(boolean indexed:new boolean[]{true,false}){
            if(!indexed)pixels[pixels.length-1]=0x00123457;
            view.setRGB(0,0,w,h,pixels,0,w);
            PngOutput.write(view,path,PngOutput.Profile.FAST);
            assertEquals(indexed?3:6,Files.readAllBytes(path)[25]);
            assertArrayEquals(pixels,ImageIO.read(path.toFile()).getRGB(0,0,w,h,null,0,w));
        }
    }

    @Test void indexedBlackPreservesEveryAlphaAndRejectsLateHiddenColor() throws Exception {
        int w=2051,h=131;
        var parent=new BufferedImage(w+7,h+5,BufferedImage.TYPE_INT_ARGB);
        parent.setRGB(1,2,0xffff0000);
        var view=parent.getSubimage(3,2,w,h);
        var random=new Random(218);
        int[] pixels=random.ints(w*h).map(i->i<<24).toArray();
        for(int i=0;i<256;i++)pixels[i]=i<<24;
        var path=directory.resolve("coverage.png");
        for(boolean indexed:new boolean[]{true,false}){
            if(!indexed)pixels[pixels.length-1]=0x00010203;
            view.setRGB(0,0,w,h,pixels,0,w);
            PngOutput.write(view,path,PngOutput.Profile.FAST);
            checkChunks(path);
            assertEquals(indexed?3:6,Files.readAllBytes(path)[25]);
            var decoded=ImageIO.read(path.toFile());
            assertArrayEquals(pixels,decoded.getRGB(0,0,w,h,null,0,w));
        }
    }

    @Test void shortRowsFlushAcrossMultipleInputBlocks() throws Exception {
        int width=127,height=149;
        var image=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
        int[] pixels=new Random(216).ints(width*height).toArray();
        image.setRGB(0,0,width,height,pixels,0,width);
        Path path=directory.resolve("short-rows.png");
        PngOutput.write(image,path,PngOutput.Profile.FAST);
        assertArrayEquals(pixels,ImageIO.read(path.toFile()).getRGB(0,0,width,height,null,0,width));
        checkChunks(path);
    }

    private static void checkChunks(Path path) throws Exception {
        try (var in = new DataInputStream(Files.newInputStream(path))) {
            assertEquals(0x89504e470d0a1a0aL, in.readLong());
            int chunks = 0;
            while (true) {
                int length = in.readInt();
                assertTrue(length >= 0 && length <= 32768);
                byte[] type = in.readNBytes(4);
                var crc = new CRC32();
                crc.update(type);
                crc.update(in.readNBytes(length));
                assertEquals(crc.getValue(), Integer.toUnsignedLong(in.readInt()));
                String name = new String(type, StandardCharsets.US_ASCII);
                if (name.equals("IEND")) break;
                if (name.equals("IDAT")) chunks++;
            }
            assertTrue(chunks > 2);
            assertEquals(-1, in.read());
        }
    }

    @Test void fastConvertsPremultipliedAndBgrPixels() throws Exception {
        for (int type : new int[]{BufferedImage.TYPE_INT_ARGB_PRE,
                BufferedImage.TYPE_INT_ARGB, BufferedImage.TYPE_3BYTE_BGR}) {
            var image = new BufferedImage(1, 1, type);
            image.setRGB(0, 0, 0x80ff00ff);
            if (type == BufferedImage.TYPE_INT_ARGB) image.coerceData(true);
            Path path = directory.resolve("fallback-" + type + ".png");
            PngOutput.write(image, path, PngOutput.Profile.FAST);
            assertEquals(image.getRGB(0, 0), ImageIO.read(path.toFile()).getRGB(0, 0));
        }
    }

    @Test void sparseHandlesAllMatchLengthsAndHiddenRgbAcrossBlocks() throws Exception {
        int width=8193,height=128;
        var parent=new BufferedImage(width+19,height+5,BufferedImage.TYPE_INT_ARGB);
        var image=parent.getSubimage(7,3,width,height);
        int[] pixels=new int[width*height];
        var random=new Random(217);
        for(int y=0;y<height;y++){
            int end=(y+1)*width;
            for(int i=y*width,run=1;i<end;run=run%130+1){
                int next=Math.min(i+run,end);
                int color=random.nextInt();
                java.util.Arrays.fill(pixels,i,next,run%3==0?color&0xffffff:color);
                i=next;
            }
        }
        image.setRGB(0,0,width,height,pixels,0,width);
        var path=directory.resolve("runs.png");
        PngOutput.write(image,path,PngOutput.Profile.SPARSE);
        checkChunks(path);
        assertArrayEquals(pixels,ImageIO.read(path.toFile()).getRGB(0,0,width,height,null,0,width));
        var fast=directory.resolve("fast.png");
        PngOutput.write(image,fast,PngOutput.Profile.FAST);
        assertNotEquals(-1L,Files.mismatch(path,fast));
    }

    @Test void sparseUsesFastForDenseImages() throws Exception {
        var image=new BufferedImage(512,256,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0,0,512,256,new Random(11).ints(512*256).toArray(),0,512);
        var path=directory.resolve("dense.png");
        var fast=directory.resolve("fast.png");
        PngOutput.write(image,path,PngOutput.Profile.SPARSE);
        PngOutput.write(image,fast,PngOutput.Profile.FAST);
        assertEquals(-1L,Files.mismatch(path,fast));
    }
}
