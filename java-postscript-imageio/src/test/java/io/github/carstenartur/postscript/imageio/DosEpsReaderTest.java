package io.github.carstenartur.postscript.imageio;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import javax.imageio.IIOException;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.junit.jupiter.api.Test;

class DosEpsReaderTest {
    private static final String EPS = "%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: -5 10 67 46\n"
            + "%%EndComments\n1 0 0 setrgbcolor -5 10 72 36 rectfill\n%%EOF\n";

    // Synthetic 30-byte EPSF DOS header. The TIFF contrasts with the red program.
    static byte[] wrap(String source, byte[] preview, boolean tiff) {
        byte[] ps = source.getBytes(StandardCharsets.US_ASCII);
        int start = 30 + ps.length;
        return ByteBuffer.allocate(start + preview.length).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0xc6d3d0c5).putInt(30).putInt(ps.length)
                .putInt(tiff ? 0 : start).putInt(tiff ? 0 : preview.length)
                .putInt(tiff ? start : 0).putInt(tiff ? preview.length : 0)
                .putShort((short) 0xffff).put(ps).put(preview).array();
    }

    static byte[] thumbnail() throws IOException {
        var image = new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB);
        image.setRGB(1, 1, 0xff0000ff);
        var out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "TIFF", out));
        return out.toByteArray();
    }

    private static MemoryCacheImageInputStream stream(byte[] bytes) {
        return new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes));
    }

    @Test void discoveryAndRenderingIgnoreLowResolutionTiff() throws IOException {
        byte[] tiff = thumbnail();
        byte[] eps = wrap(EPS, tiff, true);
        var image = ImageIO.read(new ByteArrayInputStream(eps));
        assertEquals(72, image.getWidth());
        assertEquals(0xffff0000, image.getRGB(1, 1));

        byte[] padded = ByteBuffer.allocate(eps.length + 7).position(7).put(eps).array();
        try (var in = stream(padded)) {
            var provider = new PostScriptReaderSpi();
            in.seek(7);
            assertTrue(provider.canDecodeInput(in));
            assertEquals(7, in.getStreamPosition());
            var reader = new PostScriptReader(provider);
            try {
                reader.setInput(in);
                assertTrue(reader.readerSupportsThumbnails());
                assertEquals(1, reader.getNumThumbnails(0));
                assertEquals(4, reader.getThumbnailWidth(0, 0));
                assertEquals(3, reader.getThumbnailHeight(0, 0));
                assertArrayEquals(tiff, reader.getTiffPreview(0));
                assertEquals(0, reader.getWmfPreview(0).length);
                assertEquals(0xff0000ff, reader.readThumbnail(0, 0).getRGB(1, 1));
                assertThrows(IndexOutOfBoundsException.class, () -> reader.readThumbnail(0, 1));
                assertThrows(IndexOutOfBoundsException.class, () -> reader.getNumThumbnails(1));
                var options = reader.getDefaultReadParam();
                options.setDpi(600);
                var rendered = reader.read(0, options);
                assertEquals(600, rendered.getWidth());
                assertEquals(300, rendered.getHeight());
                assertEquals(0xffff0000, rendered.getRGB(20, 20));
                assertEquals(7, in.getStreamPosition());
            } finally {
                reader.dispose();
            }
        }
    }

    @Test void thumbnailDoesNotExecuteProgramAndPreviewBytesAreDetached() throws IOException {
        byte[] wmf = {1, 0, 9, 0, 0, 3};
        try (var bad = stream(wrap(EPS.replace("rectfill", "badOperator"), thumbnail(), true));
             var meta = stream(wrap(EPS, wmf, false));
             var plain = stream(EPS.getBytes(StandardCharsets.US_ASCII))) {
            var reader = new PostScriptReader(new PostScriptReaderSpi());
            try {
                reader.setInput(bad);
                reader.getTiffPreview(0)[0] = 0;
                assertEquals(4, reader.readThumbnail(0, 0).getWidth());
                assertThrows(IIOException.class, () -> reader.read(0));
                reader.setInput(meta);
                assertEquals(0, reader.getNumThumbnails(0));
                reader.getWmfPreview(0)[0] = 0;
                assertArrayEquals(wmf, reader.getWmfPreview(0));
                assertTrue(reader.getImageMetadata(0).isEps());
                reader.setInput(plain);
                assertEquals(0, reader.getWmfPreview(0).length);
                assertThrows(IndexOutOfBoundsException.class, () -> reader.getThumbnailWidth(0, 0));
            } finally {
                reader.dispose();
            }
        }
    }

    @Test void rejectsBadRangesButDecodesPreviewOnlyOnRequest() throws IOException {
        byte[] mislabeled = wrap(EPS, EPS.getBytes(StandardCharsets.US_ASCII), true);
        var overlapping = mislabeled.clone();
        ByteBuffer.wrap(overlapping).order(ByteOrder.LITTLE_ENDIAN).putInt(20, 30);
        try (var bad = stream(overlapping); var broken = stream(mislabeled)) {
            var reader = new PostScriptReader(new PostScriptReaderSpi());
            try {
                reader.setInput(bad);
                assertThrows(IIOException.class, () -> reader.getWidth(0));
                assertEquals(0, bad.getStreamPosition());
                reader.setInput(broken);
                assertThrows(IOException.class, () -> reader.readThumbnail(0, 0));
                assertEquals(72, reader.read(0).getWidth());
            } finally {
                reader.dispose();
            }
        }
    }
}
