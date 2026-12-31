// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.imageio;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.IIOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PrintAreaTest {
    @Test void viewportUsesPointsAndRetainsDocumentBox(@TempDir Path temp) throws IOException {
        var path = Files.writeString(temp.resolve("nested.ps"), """
                %!PS-Adobe-3.0
                %%BoundingBox: 0 0 90 40
                %%EndComments
                %%BeginDocument: logo.eps
                %%BoundingBox: 20 10 30 16
                1 0 0 setrgbcolor 20 10 10 6 rectfill
                %%EndDocument
                showpage
                """);
        var whole = PostScriptImporter.openLarge(path, 144, 1);
        assertEquals(180, whole.getWidth());
        assertEquals(80, whole.getHeight());
        var cropped = PostScriptImporter.openLarge(path, 144, 1, ImportDialog.area("20 10 10 6"));
        assertEquals(20, cropped.getWidth());
        assertEquals(12, cropped.getHeight());
        assertEquals(0xff0000, cropped.getProcessor().getPixel(0,0) & 0xffffff);
        assertEquals(1.0/144, cropped.getCalibration().pixelWidth);
        assertTrue(cropped.getInfoProperty().contains("width=90.0"));
        assertTrue(cropped.getInfoProperty().contains("width=10.0"));
        assertThrows(IIOException.class, () ->
                PostScriptImporter.openLarge(path, 600, 1, ImportDialog.area("0 0 1500 1500")));
    }

    @Test void validateViewport() {
        assertNull(ImportDialog.area("  "));
        assertEquals(-1.5, ImportDialog.area(" -1.5 0 4  2 ").x());
        for (String invalid : new String[]{"0 1 2","0 0 -3 2","0 NaN 1 2","3 2 0 5","0 0 1 2 3"})
            assertThrows(IllegalArgumentException.class, () -> ImportDialog.area(invalid));
    }
}
