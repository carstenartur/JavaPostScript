package io.github.carstenartur.postscript.fop;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.ServiceLoader;
import org.apache.xmlgraphics.image.loader.ImageException;
import org.apache.xmlgraphics.image.loader.ImageFlavor;
import org.apache.xmlgraphics.image.loader.ImageInfo;
import org.apache.xmlgraphics.image.loader.impl.ImageRawStream;
import org.apache.xmlgraphics.image.loader.impl.ImageXMLDOM;
import org.apache.xmlgraphics.image.loader.spi.ImageConverter;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EpsToSvgConverterTest {
    private static final String HEADER = "%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: 5 6 25 16\n%%EndComments\n";
    private final ImageConverter provider = ServiceLoader.load(ImageConverter.class).stream()
            .filter(p -> p.type() == EpsToSvgConverter.class).findFirst().orElseThrow().get();

    private ImageXMLDOM convert(String program) throws Exception {
        var input = new ByteArrayInputStream(program.getBytes(StandardCharsets.US_ASCII));
        var info = new ImageInfo("sample.eps", "application/postscript");
        var raw = new ImageRawStream(info, ImageFlavor.RAW_EPS, input);
        return (ImageXMLDOM) provider.convert(raw, Map.of());
    }

    @Test
    void discoversProviderAndPreservesPhysicalSize() throws Exception {
        var root = convert(HEADER + "5 6 20 10 rectfill").getDocument().getDocumentElement();
        assertEquals("20.0pt", root.getAttribute("width"));
        assertEquals("10.0pt", root.getAttribute("height"));
        assertEquals(1, root.getElementsByTagName("path").getLength());
    }

    @Test
    void rejectsOversizeInputBeforeExecution() {
        var error = assertThrows(ImageException.class, () -> convert(" ".repeat(1_000_001)));
        assertTrue(error.getMessage().contains("bytes"));
    }

    @Test
    void rejectsExcessiveExtent() {
        var error = assertThrows(ImageException.class, () -> convert(HEADER.replace("25", "15000")));
        assertTrue(error.getMessage().contains("points"));
    }

    @Test
    void stopsUnboundedLoop() {
        var error = assertThrows(ImageException.class, () -> convert(HEADER + "{} loop"));
        assertTrue(error.getCause().getMessage().contains("execution limit"));
    }

    @Test
    void isolatesConsecutivePrograms() throws Exception {
        convert(HEADER + "/localValue 7 def");
        assertThrows(ImageException.class, () -> convert(HEADER + "localValue pop"));
    }
}
