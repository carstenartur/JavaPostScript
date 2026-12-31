package io.github.carstenartur.postscript.imageio;

import static org.junit.jupiter.api.Assertions.*;

import ij.ImagePlus;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.IIOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ImporterTest {
    private static final String EPS = "%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: -5 10 355 658\n"
            + "%%EndComments\n1 0 0 setrgbcolor -5 10 180 648 rectfill\n%%EOF\n";
    private static final String PS = "%!PS-Adobe-3.0\n%%Pages: 2\n%%BoundingBox: 0 0 72 36\n"
            + "%%EndComments\n/draw {0 0 72 36 rectfill showpage} def\n"
            + "1 0 0 setrgbcolor draw\n0 0 1 setrgbcolor draw\n";

    @Test void importsFiveByNineInchDosEpsAt600Dpi(@TempDir Path temp) throws IOException {
        var path = Files.write(temp.resolve("figure.eps"),
                DosEpsReaderTest.wrap(EPS, DosEpsReaderTest.thumbnail(), true));
        var plan = PostScriptImporter.plan(path, 600, 0);
        assertEquals(3000, plan.width());
        assertEquals(5400, plan.height());
        assertEquals(64_800_000L, plan.stackBytes());
        assertEquals(1, plan.documentPages());

        var image = PostScriptImporter.open(path, 600);
        assertEquals(ImagePlus.COLOR_RGB, image.getType());
        assertEquals(1, image.getStackSize());
        assertEquals(3000, image.getWidth());
        assertEquals(5400, image.getHeight());
        var calibration = image.getCalibration();
        assertEquals("inch", calibration.getUnit());
        assertEquals(5, image.getWidth() * calibration.pixelWidth, 1e-12);
        assertEquals(9, image.getHeight() * calibration.pixelHeight, 1e-12);
        assertEquals(0xff0000, image.getProcessor().getPixel(10, 10) & 0xffffff);
        assertEquals(0xffffff, image.getProcessor().getPixel(2999, 5399) & 0xffffff);
        assertTrue(image.getProperty("Info").toString().contains("EPS at 600 dpi"));
    }

    @Test void selectsOneBasedPageAndReplaysDefinitions(@TempDir Path temp) throws IOException {
        var path = Files.writeString(temp.resolve("pages.ps"), PS);
        var all = PostScriptImporter.plan(path, 72, 0);
        assertEquals(2, all.documentPages());
        assertEquals(2 * 72 * 36 * 4, all.stackBytes());
        var one = PostScriptImporter.plan(path, 72, 2);
        assertEquals(all.bytesPerPage(), one.stackBytes());
        var image = PostScriptImporter.open(path, 72, 2);
        assertEquals(1, image.getStackSize());
        assertEquals(0x0000ff, image.getProcessor().getPixel(10, 10) & 0xffffff);
        assertTrue(image.getProperty("Info").toString().contains("Page 2"));
        assertThrows(IllegalArgumentException.class, () -> PostScriptImporter.open(path, 72, -1));
        assertThrows(IllegalArgumentException.class, () -> PostScriptImporter.open(path, 72, 3));
        assertThrows(IllegalArgumentException.class, () -> PostScriptImporter.plan(path, 1201, 0));
    }

    @Test void estimatesWithoutExecutingOrCountingByReplay(@TempDir Path temp) throws IOException {
        var path = Files.writeString(temp.resolve("unknown.ps"),
                PS.replace("%%Pages: 2\n", "").replace("rectfill", "badOperator"));
        var all = PostScriptImporter.plan(path, 72, 0);
        assertEquals(-1, all.documentPages());
        assertEquals(-1, all.stackBytes());
        assertEquals(72 * 36 * 4, all.bytesPerPage());
        assertEquals(all.bytesPerPage(), PostScriptImporter.plan(path, 72, 1).stackBytes());
        assertThrows(IIOException.class, () -> PostScriptImporter.open(path, 72, 1));
    }

    @Test void largeStackCanStillBePlannedOnePageAtATime(@TempDir Path temp) throws IOException {
        var path = Files.writeString(temp.resolve("large.ps"),
                PS.replace("72 36", "360 720").replace("Pages: 2", "Pages: 3"));
        assertThrows(IIOException.class, () -> PostScriptImporter.plan(path, 600, 0));
        assertThrows(IIOException.class, () -> PostScriptImporter.open(path, 600, 0));
        assertEquals(72_000_000L, PostScriptImporter.plan(path, 600, 2).stackBytes());
        assertThrows(IIOException.class, () -> PostScriptImporter.plan(path, 1200, 2));
    }

    @Test void virtualStackOwnsSourceAndDefendsCachedPixels(@TempDir Path temp) throws IOException {
        var path = Files.writeString(temp.resolve("stack.ps"), PS.replace("%%Pages: 2\n", ""));
        var pages = PostScriptImporter.open(path, 72, 0, true, java.awt.Color.WHITE);
        Files.delete(path);
        assertTrue(pages.getStack().isVirtual());
        assertEquals(2, pages.getStackSize());
        var second = pages.getStack().getProcessor(2);
        assertEquals(255, second.getPixel(5, 5) & 0xffffff);
        second.set(5, 5, 0);
        assertEquals(255, pages.getStack().getProcessor(2).getPixel(5, 5) & 0xffffff);
        assertTrue(pages.getInfoProperty().contains("Virtual true"));
    }

    @Test void transparentCoverageAndCustomBackground(@TempDir Path temp) throws IOException {
        var file = Files.writeString(temp.resolve("coverage.eps"), EPS);
        var image = PostScriptImporter.open(file, 72, 1, false, java.awt.Color.GREEN);
        assertEquals(0x00ff00, image.getStack().getProcessor(1).getPixel(300, 30) & 0xffffff);
        var rgba = ChannelsImporter.open(file, 1, 0, 72);
        assertEquals("Alpha", rgba.getStack().getSliceLabel(4));
        assertEquals(255, rgba.getStack().getProcessor(4).get(10, 30));
        assertEquals(0, rgba.getStack().getProcessor(4).get(300, 30));
        assertEquals(1.0/72, rgba.getCalibration().pixelWidth);
    }

    @Test void nativeImagePreservesSamples(@TempDir Path temp) throws IOException {
        var path = Files.writeString(temp.resolve("native.ps"), "%!PS\n72 36 scale\n"
                + "2 1 8 [2 0 0 -1 0 1] {<4080>} image showpage\n");
        var image = ChannelsImporter.open(path, 1, 1, 600);
        assertEquals(2, image.getWidth());
        assertEquals(1, image.getHeight());
        assertArrayEquals(new byte[]{64, -128}, (byte[]) image.getStack().getPixels(1));
        assertThrows(IIOException.class, () -> ChannelsImporter.open(path, 1, 2, 72));
    }
}
