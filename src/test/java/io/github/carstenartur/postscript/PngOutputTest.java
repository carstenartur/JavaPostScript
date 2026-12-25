package io.github.carstenartur.postscript;
import io.github.carstenartur.postscript.render.PngOutput;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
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
}
