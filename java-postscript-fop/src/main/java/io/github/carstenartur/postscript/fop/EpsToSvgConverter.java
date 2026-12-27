package io.github.carstenartur.postscript.fop;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.eps.EpsReader;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import io.github.carstenartur.postscript.render.SvgRenderer;
import java.io.IOException;
import java.io.StringReader;
import java.util.Map;
import org.apache.batik.anim.dom.SAXSVGDocumentFactory;
import org.apache.batik.util.XMLResourceDescriptor;
import org.apache.fop.image.loader.batik.BatikImageFlavors;
import org.apache.xmlgraphics.image.loader.Image;
import org.apache.xmlgraphics.image.loader.ImageException;
import org.apache.xmlgraphics.image.loader.ImageFlavor;
import org.apache.xmlgraphics.image.loader.impl.AbstractImageConverter;
import org.apache.xmlgraphics.image.loader.impl.ImageRawStream;
import org.apache.xmlgraphics.image.loader.impl.ImageXMLDOM;
import org.w3c.dom.Element;

/** Stateless XML Graphics provider for trusted EPS files. Installation opts in all factories. */
public final class EpsToSvgConverter extends AbstractImageConverter {
    private static final int INPUT_BYTES = 1_000_000;
    private static final int STEPS = 1_000_000;
    private static final int MAX_POINTS = 14_400;
    private static final int SVG_CHARS = 16_000_000;

    @Override
    public ImageFlavor getSourceFlavor() {
        return ImageFlavor.RAW_EPS;
    }

    @Override
    public ImageFlavor getTargetFlavor() {
        return BatikImageFlavors.SVG_DOM;
    }

    @Override
    public Image convert(Image source, Map<String, Object> hints) throws IOException, ImageException {
        checkSourceFlavor(source);
        if (!(source instanceof ImageRawStream stream)) {
            throw new ImageException("Expected an EPS byte stream");
        }
        byte[] eps;
        try (var input = stream.createInputStream()) {
            eps = input.readNBytes(INPUT_BYTES + 1);
        }
        if (eps.length > INPUT_BYTES) {
            throw new ImageException("EPS input exceeds " + INPUT_BYTES + " bytes");
        }

        try {
            var engine = new Interpreter(STEPS, new Java2DFontMetrics());
            var program = new EpsReader(engine, INPUT_BYTES).readStreaming(eps);
            var box = program.viewport();
            if (Math.max(box.width(), box.height()) > MAX_POINTS) {
                throw new ImageException("EPS extent exceeds " + MAX_POINTS + " points");
            }
            String markup = new SvgRenderer().render(program.interpret(engine), box);
            if (markup.length() > SVG_CHARS) {
                throw new ImageException("Generated SVG exceeds DOM input limit");
            }

            // Only parse our renderer's output. Never feed source XML to Batik.
            var factory = new SAXSVGDocumentFactory(XMLResourceDescriptor.getXMLParserClassName());
            var svg = factory.createSVGDocument(null, new StringReader(markup));
            Element root = svg.getDocumentElement();
            root.setAttribute("width", box.width() + "pt");
            root.setAttribute("height", box.height() + "pt");
            adaptEmbeddedImages(root);
            return new ImageXMLDOM(source.getInfo(), svg, BatikImageFlavors.SVG_DOM);
        } catch (RuntimeException failure) {
            throw new ImageException("EPS interpretation failed", failure);
        }
    }

    private static void adaptEmbeddedImages(Element root) throws ImageException {
        // Batik consumes SVG 1.1 XLink attributes and rendering hints.
        var nodes = root.getElementsByTagNameNS(root.getNamespaceURI(), "image");
        for (int index = 0; index < nodes.getLength(); index++) {
            Element node = (Element) nodes.item(index);
            String data = node.getAttribute("href");
            if (!data.startsWith("data:image/png;base64,")) {
                throw new ImageException("Only inline PNG data is supported");
            }
            node.removeAttribute("href");
            node.setAttributeNS("http://www.w3.org/1999/xlink", "xlink:href", data);
            if ("pixelated".equals(node.getAttribute("image-rendering"))) {
                node.setAttribute("image-rendering", "optimizeSpeed");
            }
        }
    }
}
