// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.imageio;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.IIOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PrintImportTest {
    private static final String PS = "%!PS-Adobe-3.0\n";
    private static final String EPS = "%!PS-Adobe-3.0 EPSF-3.0\n";

    @Test void opaqueDataCannotSupplyPageMetadata() throws IOException {
        String payload = "%%EndBinary\r\n%%BoundingBox: 0 0 900 900\r\n";
        String source = PS + "%%BoundingBox: (atend)\n%%EndComments\n"
                + "%%BeginBinary: " + payload.length() + "\r\n" + payload + "%%EndBinary\r\n"
                + "%%BeginData: 2 ASCII Lines\n%%Trailer\n%%Pages: 40\n%%EndData\n"
                + "%%BoundingBox: -2 0 6 8\n%%Trailer\n%%Pages: 1\n";
        Header h = Header.parse(source.getBytes(StandardCharsets.ISO_8859_1), ImportProfile.IMAGE_IO);
        assertEquals(1, h.pages());
        assertEquals(8, h.metadata().bounds().width());
        assertThrows(IIOException.class, () -> DscSections.metadata("%%BeginData: 1 ASCII Lines\nabc"));
        assertThrows(IIOException.class, () -> DscSections.metadata("%%BeginBinary: -1\n%%EndBinary"));
        assertFalse(DscSections.metadata("%%BeginData:\n0fff%%EndData\n").contains("0fff"));
    }

    @Test void dataRemainsExecutable(@TempDir Path temp) throws IOException {
        var path = Files.writeString(temp.resolve("r.eps"), EPS + "%%BoundingBox: 0 0 8 8\n"
                + "%%EndComments\n%%BeginData: 1 ASCII Lines\n1 0 0 setrgbcolor 0 0 8 8 rectfill\n%%EndData\n");
        assertEquals(0xff0000, PostScriptImporter.open(path, 72, 1).getProcessor().getPixel(4,4) & 0xffffff);
    }

    @Test void printEnvelopeAndImageIoCropAreDistinct(@TempDir Path temp) throws IOException {
        String input = EPS + "%%BoundingBox: -2 0 73 51\n%%HiResBoundingBox: -1.5 0 72 50\n";
        var path = Files.writeString(temp.resolve("bounds.eps"), input);
        var plan = PostScriptImporter.plan(path, 600, 1);
        assertEquals(625, plan.width());
        assertEquals(425, plan.height());
        var h = Header.parse(input.getBytes(StandardCharsets.US_ASCII), ImportProfile.IMAGE_IO);
        assertEquals(73.5, h.metadata().bounds().width());
    }

    @Test void legacyArtworkAndNestedDocuments(@TempDir Path temp) throws IOException {
        var path = Files.writeString(temp.resolve("legacy.ps"), PS + "\n%%Pages: 0\n"
                + "%%BoundingBox: -0.5 1.1 3.9 5.2\n%%EndComments\n0 0 4 4 rectfill\n");
        var image = PostScriptImporter.open(path, 72, 1);
        assertEquals(5, image.getWidth());
        assertEquals(5, image.getHeight());
        Files.writeString(path, PS + "%%EndComments\n%%BeginDocument: logo.eps\n"
                + "%%BoundingBox: 0 0 10 10\n%%EndDocument\n");
        assertEquals(612, PostScriptImporter.plan(path,72,1).width());
    }

    @Test void largeImportIsExplicit(@TempDir Path temp) throws IOException {
        var path = Files.writeString(temp.resolve("large.ps"), PS + "%%Pages: 1111\n"
                + "%%BoundingBox: 0 0 10 10\n%%EndComments\n0 0 10 10 rectfill showpage\n");
        assertThrows(IIOException.class, () -> PostScriptImporter.open(path, 72, 1));
        assertEquals(10, PostScriptImporter.openLarge(path, 72, 1).getWidth());
        assertThrows(IllegalArgumentException.class, () -> PostScriptImporter.openLarge(path, 72, 0));
        assertEquals(40_000_000L, ImportProfile.ISOLATED.pixels());
        assertEquals(2_000_000, ImportProfile.ISOLATED.steps());
    }
}
