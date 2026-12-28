package io.github.carstenartur.postscript.fop;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

@EnabledIfSystemProperty(named = "eps.cases", matches = ".+")
class PublicationTest {
    private static final int SCALE = 2;

    @Test void placesThreeVectorFiguresAndSearchableCaptions() throws Exception {
        Path inputs = Path.of(System.getProperty("eps.cases"));
        Path output = Path.of("target", "publication");
        Path preview = output.resolve("publication.png");
        Files.deleteIfExists(preview);
        Path pdf = Publication.publish(Path.of("publication", "publication.fo"), inputs, output);
        try (var document = Loader.loadPDF(pdf.toFile())) {
            assertEquals(1, document.getNumberOfPages());
            String text = new PDFTextStripper().getText(document);
            for (String caption : new String[]{"Cassandra", "Matplotlib", "VisiCutR"}) {
                assertTrue(text.contains(caption), () -> "Missing searchable caption: " + caption);
            }

            var page = document.getPage(0);
            int cubics = 0;
            for (Object token : new PDFStreamParser(page).parse()) {
                if (token instanceof Operator op) {
                    // FOP 2.12 emits these SVG paths inline. No image or form should replace them.
                    switch (op.getName()) {
                        case "BI", "Do" -> fail("Unexpected inline image or XObject in vector sample");
                        case "c" -> cubics++;
                        default -> { }
                    }
                }
            }
            assertTrue(cubics >= 10, "Missing PDF curve segments");

            var image = new PDFRenderer(document).renderImage(0, SCALE);
            assertTrue(ImageIO.write(image, "PNG", preview.toFile()));
            assertEquals(612 * SCALE, image.getWidth());
            assertEquals(792 * SCALE, image.getHeight());
            // Only the artwork occupies the right column between the horizontal rules.
            requireInk(image, "Cassandra mark", 140, 303, 2000);
            requireInk(image, "Matplotlib plot", 320, 505, 500);
            requireInk(image, "VisiCutR paths", 525, 700, 200);
            System.out.println("Verified " + pdf + " with three figures and " + cubics + " cubic segments");
        }
    }

    private static void requireInk(BufferedImage image, String name, int top, int bottom, int minimum) {
        int count = 0;
        for (int y = top * SCALE; y < bottom * SCALE; y++) {
            for (int x = 299 * SCALE; x < 565 * SCALE; x++) {
                int rgb = image.getRGB(x, y);
                if ((rgb & 255) < 225 || ((rgb >> 8) & 255) < 225 || ((rgb >> 16) & 255) < 225) count++;
            }
        }
        assertTrue(count >= minimum, name + " has only " + count + " non-white pixels");
    }
}
