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
}
