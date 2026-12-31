// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.imageio;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PrintDeviceTest {
    @Test void selectedEagerAndVirtualUseSameDevice(@TempDir Path temp) throws IOException {
        var path = Files.writeString(temp.resolve("device.ps"), """
                %!PS-Adobe-3.0
                %%BoundingBox: 10 20 60 60
                %%EndComments
                10 20 transform 80 eq exch 0 eq and
                { 1 0 0 setrgbcolor } { 0 0 1 setrgbcolor } ifelse
                10 20 50 40 rectfill showpage
                """);
        for (int page : new int[]{0, 1}) {
            var image = PostScriptImporter.open(path, 144, page);
            assertEquals(0xff0000, image.getProcessor().getPixel(10, 10) & 0xffffff);
        }
        var virtual = PostScriptImporter.open(path, 144, 0, true, Color.WHITE);
        assertEquals(0xff0000, virtual.getStack().getProcessor(1).getPixel(10, 10) & 0xffffff);
    }

    @Test void copiedDefaultRenderingPreservesCieImage(@TempDir Path temp) throws IOException {
        String header = "%!PS-Adobe-3.0\n%%BoundingBox: 0 0 8 8\n%%EndComments\n";
        String copy = "currentcolorrendering 8 dict copy dup /MatrixPQR [1 0 0 0 1 0 0 0 1] put setcolorrendering\n";
        String image = """
                [/CIEBasedABC << /WhitePoint [.95047 1 1.08883]
                   /MatrixABC [.4124564 .2126729 .0193339 .3575761 .7151522 .119192 .1804375 .072175 .9503041]
                >>] setcolorspace
                8 8 scale
                << /ImageType 1 /Width 1 /Height 1 /BitsPerComponent 8
                   /ImageMatrix [1 0 0 -1 0 1] /Decode [0 1 0 1 0 1] /DataSource <804020> >> image showpage
                """;
        var a = Files.writeString(temp.resolve("base.ps"), header + image);
        var b = Files.writeString(temp.resolve("copy.ps"), header + copy + image);
        int pixel = PostScriptImporter.openLarge(a, 600, 1).getProcessor().getPixel(20, 20) & 0xffffff;
        assertTrue((pixel >> 16) > 180 && (pixel >> 16) < 195);
        assertEquals(pixel, PostScriptImporter.openLarge(b, 600, 1).getProcessor().getPixel(20, 20) & 0xffffff);
    }

    @Test void tableIsBoundedAndSnapshotted(@TempDir Path temp) throws IOException {
        var file = temp.resolve("grid.bin");
        int length = 3 * 21 * 21 * 21 * 21;
        for (int size : new int[]{length - 1, length + 1}) {
            Files.write(file, new byte[size]);
            assertThrows(IOException.class, () -> ImportProfile.trusted(false, file.toString()));
        }
        byte[] table = new byte[length];
        table[0] = (byte) 255;
        Files.write(file, table);
        var profile = ImportProfile.trusted(true, file.toString());
        Files.delete(file);
        assertEquals(1, profile.colors().toRgb(0,0,0,0).red());
        assertNull(ImportProfile.IMAGE_IO.colors());
        assertNull(ImportProfile.ISOLATED.colors());
    }
}
