package io.github.carstenartur.postscript.imageio;

import static org.junit.jupiter.api.Assertions.*;

import io.github.carstenartur.document.desktop.DocumentReadParam;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.IIOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReaderTest {
    private static final String EPS = "%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: -5 10 67 46\n"
            + "%%EndComments\n1 0 0 setrgbcolor -5 10 72 36 rectfill\n";
    private static final String PS = "%!PS-Adobe-3.0\n%%Pages: 2\n%%BoundingBox: 0 0 72 36\n%%EndComments\n"
            + "/draw {0 0 72 36 rectfill showpage} def\n1 0 0 setrgbcolor draw\n0 0 1 setrgbcolor draw\n";

    private static MemoryCacheImageInputStream input(String data) {
        return new MemoryCacheImageInputStream(new ByteArrayInputStream(data.getBytes(StandardCharsets.US_ASCII)));
    }

    private static PostScriptReader reader(String data) {
        var reader = new PostScriptReader(new PostScriptReaderSpi());
        reader.setInput(input(data));
        return reader;
    }

    @Test void automaticDiscovery(@TempDir Path temp) throws IOException {
        for (String data : new String[]{EPS, PS}) {
            Path path = Files.writeString(temp.resolve("no-extension"), data);
            assertEquals(0xffff0000, ImageIO.read(path.toFile()).getRGB(10, 10));
        }
        assertFalse(ImageIO.getImageReadersByMIMEType("application/postscript").hasNext());
        assertTrue(ImageIO.getImageReadersBySuffix("eps").next() instanceof PostScriptReader);
    }

    @Test void signatureProbePreservesPosition() throws IOException {
        var provider = new PostScriptReaderSpi();
        for (String text : new String[]{"", "%PDF-1.6", "%!PS-Adobe-3.0", "GIF89a", "%!\n"}) {
            try (var stream = input("offset" + text)) {
                stream.seek(6);
                assertEquals(text.startsWith("%!"), provider.canDecodeInput(stream));
                assertEquals(6, stream.getStreamPosition());
            }
        }
    }

    @Test void metadataDoesNotExecute() throws IOException {
        var reader = reader(EPS.replace("-5 10 67 46", "(atend)")
                + "badOperator\n%%Trailer\n%%BoundingBox: -5 10 67 46\n");
        assertEquals(72, reader.getWidth(0));
        assertEquals(36, reader.getHeight(0));
        assertEquals(-5, reader.getImageMetadata(0).bounds().x());
        assertTrue(reader.getImageMetadata(0).isEps());
        assertNotNull(reader.getImageMetadata(0).getAsTree("javax_imageio_1.0"));
        assertThrows(IIOException.class, () -> reader.read(0));
    }

    @Test void resolutionAndRegion() throws IOException {
        var reader = reader(EPS);
        var param = reader.getDefaultReadParam();
        param.setDpi(600);
        var image = reader.read(0, param);
        assertEquals(600, image.getWidth());
        assertEquals(300, image.getHeight());
        assertEquals(0xffff0000, image.getRGB(599, 299));
        param.setSourceRegion(new Rectangle(4, 8, 24, 12));
        param.setSourceSubsampling(2, 3, 0, 0);
        param.setDestinationOffset(new Point(2, 1));
        var crop = reader.read(0, param);
        assertEquals(14, crop.getWidth());
        assertEquals(5, crop.getHeight());
        assertEquals(0, crop.getRGB(0, 0));
        assertEquals(0xffff0000, crop.getRGB(2, 1));
    }

    @Test void commonReadParamClipsSamplesAtRequestedResolution() throws IOException {
        var reader = reader(EPS + "0 0 1 setrgbcolor 31 10 36 36 rectfill\n");
        assertEquals(72, reader.getDefaultReadParam().getDpi());
        assertEquals(72, reader.read(0, new ImageReadParam()).getWidth());
        var param = new DocumentReadParam();
        param.setDpi(144);
        assertEquals(144, reader.read(0, param).getWidth());
        var target = new BufferedImage(8, 9, BufferedImage.TYPE_INT_ARGB);
        param.setDestination(target);
        param.setSourceRegion(new Rectangle(65, 4, 16, 12));
        param.setSourceSubsampling(3, 2, 1, 1);
        param.setDestinationOffset(new Point(-1, 1));
        assertSame(target, reader.read(0, param));
        // The clipped run begins at x=69, then samples the blue half at x=72.
        assertEquals(0xffff0000, target.getRGB(0, 1));
        assertEquals(0xff0000ff, target.getRGB(1, 1));
        assertEquals(0xff0000ff, target.getRGB(3, 6));
        assertEquals(0, target.getRGB(0, 0));
        assertEquals(0, target.getRGB(4, 1));
        assertEquals(0, target.getRGB(1, 7));
    }

    @Test void commonLayoutRejectsUnsupportedBandsTypesAndOverflowingSampling() {
        var reader = reader(EPS);
        var bands = new DocumentReadParam();
        bands.setSourceBands(new int[]{0});
        assertThrows(IIOException.class, () -> reader.read(0, bands));
        var type = new DocumentReadParam();
        type.setDestinationType(ImageTypeSpecifier.createFromBufferedImageType(BufferedImage.TYPE_BYTE_GRAY));
        assertThrows(IIOException.class, () -> reader.read(0, type));
        var extreme = new DocumentReadParam();
        extreme.setSourceSubsampling(Integer.MAX_VALUE, 1, 0, 0);
        assertThrows(IIOException.class, () -> reader.read(0, extreme));
        extreme.setSourceSubsampling(65536, 65536, 0, 0);
        for (var point : new Point[]{new Point(-65536, 0), new Point(0, -65536)}) {
            extreme.setDestinationOffset(point);
            assertThrows(IIOException.class, () -> reader.read(0, extreme));
        }
    }

    @Test void pageSelectionAndReset() throws IOException {
        var reader = reader(PS);
        assertEquals(2, reader.getNumImages(false));
        assertEquals(0xff0000ff, reader.read(1).getRGB(4, 4));
        assertEquals(0xffff0000, reader.read(0).getRGB(4, 4));
        assertThrows(IndexOutOfBoundsException.class, () -> reader.read(2));
        reader.setInput(input(EPS));
        assertEquals(1, reader.getNumImages(false));
        reader.reset();
        assertThrows(IllegalStateException.class, () -> reader.getWidth(0));
    }

    @Test void unknownCountAndForwardMode() throws IOException {
        var reader = reader(PS.replace("%%Pages: 2", ""));
        assertEquals(-1, reader.getNumImages(false));
        assertEquals(2, reader.getNumImages(true));
        reader.setInput(input(PS), true);
        assertThrows(IllegalStateException.class, () -> reader.getNumImages(true));
        reader.read(1);
        assertThrows(IndexOutOfBoundsException.class, () -> reader.read(0));
    }

    @Test void boundsExecutionAndMemory() {
        var reader = reader(EPS + "{} loop");
        assertThrows(IIOException.class, () -> reader.read(0));
        assertThrows(IIOException.class, () -> reader(EPS.replace("67 46", "20000 20000")).read(0));
        assertThrows(IIOException.class, () -> reader(PS.replace("Pages: 2", "Pages: 257")).getWidth(0));
        assertThrows(IIOException.class, () -> reader(EPS + " ".repeat(8_000_000)).getWidth(0));
        assertThrows(IllegalArgumentException.class, () -> reader.getDefaultReadParam().setDpi(1201));
    }

    @Test void dscTrailerWithoutEvaluation() throws IOException {
        var reader = reader("%!PS-Adobe-3.0\n%%Pages: (atend)\n%%BoundingBox: (atend)\n"
                + "%%EndComments\nunknownOperator\n%%Trailer\n%%Pages: 3\n%%BoundingBox: -2 -1 30 47\n");
        assertEquals(3, reader.getNumImages(false));
        assertEquals(32, reader.getWidth(2));
        assertEquals(48, reader.getHeight(2));
        assertThrows(IIOException.class, () -> reader.read(0));
    }

    @Test void highResolutionBoundsAndDestination() throws IOException {
        var reader = reader(EPS.replace("-5 10 67 46", "0 0 595 842"));
        var param = reader.getDefaultReadParam();
        param.setDpi(1200);
        assertThrows(IIOException.class, () -> reader.read(0, param));
        param.setDpi(72);
        param.setDestinationOffset(new Point(100000, 100000));
        assertThrows(IIOException.class, () -> reader.read(0, param));
    }

    @Test void imageJStack(@TempDir Path temp) throws IOException {
        var stack = PostScriptImporter.open(Files.writeString(temp.resolve("pages.ps"), PS), 600);
        assertEquals(2, stack.getStackSize());
        assertEquals(600, stack.getWidth());
        assertEquals(300, stack.getHeight());
        assertEquals(1.0 / 600, stack.getCalibration().pixelWidth);
        assertEquals(0xff0000, stack.getStack().getProcessor(1).getPixel(10, 10) & 0xffffff);
        assertEquals(0x0000ff, stack.getStack().getProcessor(2).getPixel(10, 10) & 0xffffff);
        assertEquals(1, PostScriptImporter.open(Files.writeString(temp.resolve("test.eps"), EPS), 72)
                .getStackSize());
    }

    @Test void twelveMonkeysKeepsJpegAndTiff() throws IOException {
        for (String format : new String[]{"JPEG", "TIFF"}) {
            var out = new ByteArrayOutputStream();
            var source = new BufferedImage(12, 9, BufferedImage.TYPE_INT_RGB);
            assertTrue(ImageIO.write(source, format, out));
            try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(out.toByteArray()))) {
                var decoder = ImageIO.getImageReaders(stream).next();
                try {
                    assertTrue(decoder.getClass().getName().startsWith("com.twelvemonkeys."), decoder.toString());
                    decoder.setInput(stream);
                    assertEquals(12, decoder.read(0).getWidth());
                } finally {
                    decoder.dispose();
                }
            }
        }
    }
}
