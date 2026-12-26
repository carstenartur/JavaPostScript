package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.Color;
import io.github.carstenartur.postscript.GraphicsModel.Drawing;
import io.github.carstenartur.postscript.GraphicsModel.Matrix;
import io.github.carstenartur.postscript.RasterImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class EmbeddedPngTest {
    @ParameterizedTest
    @EnumSource(RasterImage.Format.class)
    void preservesEveryChannelAcrossBlockAndRowBoundaries(RasterImage.Format format) throws IOException {
        for (int width : new int[]{1, 2048, 2051}) {
            int height = 3;
            byte[] data = new byte[width * height * format.components()];
            new Random(215).nextBytes(data);
            var raster = new RasterImage(width, height, format, data, Matrix.identity(), width * height);
            var drawing = Drawing.image(raster, new Color(.2, .4, .6), null);
            var decoded = ImageIO.read(new ByteArrayInputStream(RasterPng.encode(drawing)));
            int[] expected = new int[width * height];
            raster.copyArgb(expected, 0x336699);
            assertArrayEquals(expected, decoded.getRGB(0, 0, width, height, null, 0, width));
        }
    }
}
