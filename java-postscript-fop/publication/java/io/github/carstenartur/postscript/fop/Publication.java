package io.github.carstenartur.postscript.fop;

import io.github.carstenartur.postscript.eps.EpsContainer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import javax.xml.XMLConstants;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.sax.SAXResult;
import javax.xml.transform.stream.StreamSource;
import org.apache.fop.apps.FopFactory;
import org.apache.fop.apps.MimeConstants;
import org.apache.fop.events.EventFormatter;
import org.apache.fop.events.model.EventSeverity;

/** A local, trusted XSL-FO document and three pinned EPS inputs. */
final class Publication {
    private static final int INPUT_LIMIT = 1_000_000;

    private Publication() { }

    static Path publish(Path template, Path inputs, Path output) throws Exception {
        Files.createDirectories(output);
        Path pdf = output.resolve("publication.pdf");
        Files.deleteIfExists(pdf);
        prepare(inputs.resolve("cassandra/cassandra-mark-on-light.eps"), output.resolve("mark.eps"));
        prepare(inputs.resolve("science/type3.eps"), output.resolve("plot.eps"));
        prepare(inputs.resolve("visicut/import_eps_curves.eps"), output.resolve("curves.eps"));
        Path fo = Files.copy(template, output.resolve("publication.fo"), StandardCopyOption.REPLACE_EXISTING);

        var agent = FopFactory.newInstance(output.toUri()).newFOUserAgent();
        agent.setTitle("Three figures in EPS");
        agent.setCreator("Apache FOP with JavaPostScript");
        var errors = new ArrayList<String>();
        agent.getEventBroadcaster().addEventListener(event -> {
            if (event.getSeverity() == EventSeverity.ERROR || event.getSeverity() == EventSeverity.FATAL) {
                errors.add(EventFormatter.format(event));
            }
        });

        var factory = TransformerFactory.newDefaultInstance();
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        var bytes = new ByteArrayOutputStream();
        var fop = agent.newFop(MimeConstants.MIME_PDF, bytes);
        factory.newTransformer().transform(new StreamSource(fo.toFile()), new SAXResult(fop.getDefaultHandler()));
        // FOP can recover from a missing figure and still return a valid PDF.
        if (!errors.isEmpty()) throw new IOException(String.join(System.lineSeparator(), errors));
        return Files.write(pdf, bytes.toByteArray());
    }

    // Validate the entire file before FOP's own preloader can seek past the header.
    private static void prepare(Path source, Path destination) throws IOException {
        byte[] bytes;
        try (var in = Files.newInputStream(source)) {
            bytes = in.readNBytes(INPUT_LIMIT + 1);
        }
        try {
            var program = EpsContainer.parse(bytes, INPUT_LIMIT).postScript();
            try (var out = Files.newOutputStream(destination)) {
                out.write(bytes, program.offset(), program.length());
            }
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid EPS input " + source, ex);
        }
    }
}
