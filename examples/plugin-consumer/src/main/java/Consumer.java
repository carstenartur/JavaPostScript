import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.sax.SAXResult;
import javax.xml.transform.stream.StreamSource;
import org.apache.fop.apps.FopFactory;
import org.apache.fop.apps.MimeConstants;
import org.apache.fop.events.model.EventSeverity;

public class Consumer {
    public static void main(String[] args) throws Exception {
        byte[] eps = """
                %!PS-Adobe-3.0 EPSF-3.0
                %%BoundingBox: 0 0 72 36
                %%EndComments
                0 0 1 setrgbcolor 0 0 72 36 rectfill
                1 1 0 setrgbcolor 36 18 10 0 360 arc fill
                """.getBytes(StandardCharsets.US_ASCII);
        var image = ImageIO.read(new ByteArrayInputStream(eps));
        if (image == null || image.getWidth() != 72 || image.getHeight() != 36
                || image.getRGB(36, 18) != 0xffffff00 || image.getRGB(4, 4) != 0xff0000ff) {
            throw new AssertionError("Unexpected EPS raster");
        }
        System.out.println("ImageIO OK: 72 x 36");
        Path dir = Files.createTempDirectory("jps");
        Path file = dir.resolve("sample.eps");
        try {
            Files.write(file, eps);
            var factory = FopFactory.newInstance(dir.toUri());
            var agent = factory.newFOUserAgent();
            agent.getEventBroadcaster().addEventListener(e -> {
                if (e.getSeverity() == EventSeverity.ERROR || e.getSeverity() == EventSeverity.FATAL) {
                    throw new IllegalStateException(e.getEventID());
                }
            });
            var out = new ByteArrayOutputStream();
            var fop = factory.newFop(MimeConstants.MIME_PDF, agent, out);
            var fo = """
                    <fo:root xmlns:fo="http://www.w3.org/1999/XSL/Format">
                      <fo:layout-master-set>
                        <fo:simple-page-master master-name="p" page-width="144pt" page-height="108pt">
                          <fo:region-body/>
                        </fo:simple-page-master>
                      </fo:layout-master-set>
                      <fo:page-sequence master-reference="p">
                        <fo:flow flow-name="xsl-region-body"><fo:block>
                          <fo:external-graphic src="url(sample.eps)"/>
                        </fo:block></fo:flow>
                      </fo:page-sequence>
                    </fo:root>
                    """;
            TransformerFactory.newInstance().newTransformer().transform(
                    new StreamSource(new StringReader(fo)), new SAXResult(fop.getDefaultHandler()));
            Files.write(Path.of("example.pdf"), out.toByteArray());
            System.out.println("FOP OK: example.pdf");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
    }
}
