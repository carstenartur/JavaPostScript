// SPDX-License-Identifier: MIT
import io.github.carstenartur.postscript.browser.BrowserApi;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Cold JVM entry point. The output buffer spans at most one raster band. */
final class Ppm600 implements BrowserApi.Pixels {
    private final byte[] rgb;
    private int used;

    private Ppm600(int pixels) {
        rgb = new byte[3 * pixels];
    }

    private void writePixel(int rgba) {
        rgb[used++] = (byte) rgba;
        rgb[used++] = (byte) (rgba >>> 8);
        rgb[used++] = (byte) (rgba >>> 16);
    }

    @Override public void put(int offset, int count, int a, int b, int c, int d, int e, int f, int g, int h) {
        if (count < 1 || count > 8 || used != 3 * offset) throw new IllegalStateException("Pixel order");
        writePixel(a);
        if (count >= 2) writePixel(b);
        if (count >= 3) writePixel(c);
        if (count >= 4) writePixel(d);
        if (count >= 5) writePixel(e);
        if (count >= 6) writePixel(f);
        if (count >= 7) writePixel(g);
        if (count >= 8) writePixel(h);
    }

    private static String bytes(String path) throws IOException {
        return Files.readString(Path.of(path), StandardCharsets.ISO_8859_1);
    }

    public static void main(String[] args) throws IOException {
        int x = Integer.parseInt(args[0]), y = Integer.parseInt(args[1]);
        int w = Integer.parseInt(args[2]), h = Integer.parseInt(args[3]);
        String prefix = x == 0 && y == 0 ? "" : -x + " " + -y + " translate\n";
        BrowserApi.setRasterFonts(bytes("/faces.bin"));
        BrowserApi.setRasterCmyk(21, bytes("/grid.bin"));
        int rows = Math.min(192, 4_000_000 / w);
        if (rows < 1) throw new IOException("Row too wide");
        var band = new Ppm600(w * rows);
        try (var out = Files.newOutputStream(Path.of("/out/page.ppm"))) {
            BrowserApi.openFirstRaster(prefix + bytes("/input.ps"), 120_000_000, w, h, 600);
            out.write(("P6\n" + w + " " + h + "\n255\n").getBytes(StandardCharsets.US_ASCII));
            for (int top = 0; top < h; top += rows) {
                int count = Math.min(h - top, rows);
                band.used = 0;
                BrowserApi.copyRasterBand(w, h, top, count, band);
                if (band.used != 3 * w * count) throw new IOException("Incomplete band");
                out.write(band.rgb, 0, band.used);
            }
        } finally {
            BrowserApi.clearRasterPage();
        }
    }
}
