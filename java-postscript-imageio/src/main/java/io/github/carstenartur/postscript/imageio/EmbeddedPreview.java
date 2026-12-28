package io.github.carstenartur.postscript.imageio;

import io.github.carstenartur.postscript.eps.EpsContainer;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.IIOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Preview bytes remain isolated from the PS source and never reach its interpreter. */
final class EmbeddedPreview {
    private static final byte[] ABSENT = new byte[0];
    static final EmbeddedPreview NONE = new EmbeddedPreview(ABSENT, ABSENT);

    private final byte[] tiff;
    private final byte[] wmf;

    private EmbeddedPreview(byte[] tiff, byte[] wmf) {
        this.tiff = tiff;
        this.wmf = wmf;
    }

    static EmbeddedPreview extract(EpsContainer container, byte[] source) {
        return new EmbeddedPreview(
                container.tiff().present() ? container.tiff().copyOf(source) : ABSENT,
                container.wmf().present() ? container.wmf().copyOf(source) : ABSENT);
    }

    boolean hasTiff() { return tiff.length != 0; }
    byte[] tiffBytes() { return tiff.clone(); }
    byte[] wmfBytes() { return wmf.clone(); }

    Dimension dimensions() throws IOException {
        return withTiff((reader, size) -> size);
    }

    BufferedImage read() throws IOException {
        return withTiff((reader, size) -> reader.read(0));
    }

    @FunctionalInterface
    private interface TiffAction<T> {
        T apply(ImageReader reader, Dimension size) throws IOException;
    }

    // Only try TIFF, even if the embedded bytes resemble a PostScript program.
    // Ask for dimensions before allocating pixels. Do not retain decoded previews.
    private <T> T withTiff(TiffAction<T> action) throws IOException {
        var candidates = ImageIO.getImageReadersByFormatName("TIFF");
        if (!candidates.hasNext()) throw new IIOException("No TIFF reader");
        try (var in = new MemoryCacheImageInputStream(new ByteArrayInputStream(tiff))) {
            var decoder = candidates.next();
            try {
                decoder.setInput(in, false, true);
                int width = decoder.getWidth(0);
                int height = decoder.getHeight(0);
                if (width <= 0 || height <= 0 || width > 65535 || height > 65535
                        || (long) width * height > 2_000_000) {
                    throw new IIOException("TIFF preview exceeds limits");
                }
                return action.apply(decoder, new Dimension(width, height));
            } finally {
                decoder.dispose();
            }
        } catch (RuntimeException ex) {
            throw new IIOException("Invalid TIFF preview", ex);
        }
    }
}
