package io.github.carstenartur.postscript.imageio;

import io.github.carstenartur.postscript.eps.EpsContainer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.imageio.ImageReader;
import javax.imageio.spi.ImageReaderSpi;
import javax.imageio.stream.ImageInputStream;

/** Signature detection never interprets the program or consumes the stream. */
public final class PostScriptReaderSpi extends ImageReaderSpi {
    public PostScriptReaderSpi() {
        // FOP maps application/postscript to RAW_EPS. Advertising it here
        // would also enable its cheaper ImageIO raster loader for EPS.
        super("JavaPostScript", "0.1.0-SNAPSHOT", new String[]{"PostScript", "PS", "EPS"},
                new String[]{"ps", "eps", "epsf"}, new String[]{"image/x-eps", "image/x-ps"},
                PostScriptReader.class.getName(), new Class<?>[]{ImageInputStream.class}, null,
                false, null, null, null, null, true, null, null, null, null);
    }

    static boolean matches(String line) {
        return line.equals("%!") || line.startsWith("%!PS") || line.startsWith("%! ");
    }

    @Override public boolean canDecodeInput(Object source) throws IOException {
        if (!(source instanceof ImageInputStream in)) return false;
        in.mark();
        try {
            byte[] prefix = new byte[5];
            int n = 0;
            while (n < prefix.length) {
                int b = in.read();
                if (b < 0 || b == 10 || b == 13) break;
                prefix[n++] = (byte)b;
            }
            return EpsContainer.isDos(prefix)
                    || matches(new String(prefix, 0, n, StandardCharsets.US_ASCII));
        } finally {
            in.reset();
        }
    }

    @Override public ImageReader createReaderInstance(Object extension) {
        return new PostScriptReader(this);
    }

    @Override public String getDescription(Locale locale) {
        return "JavaPostScript reader for trusted PS, EPS and DOS EPS";
    }
}
