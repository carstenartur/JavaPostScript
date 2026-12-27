import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;

// Run without ImageJ, TwelveMonkeys or the standalone interpreter on the class path.
public class Standalone {
    public static void main(String[] args) throws Exception {
        String eps = "%!PS-Adobe-3.0 EPSF-3.0\n%%BoundingBox: 0 0 595 842\n"
                + "0 1 0 setrgbcolor 0 0 595 842 rectfill\n";
        byte[] source = eps.getBytes(StandardCharsets.US_ASCII);
        var first = ImageIO.read(new ByteArrayInputStream(source));
        if (first == null || first.getWidth() != 595 || first.getRGB(10, 10) != 0xff00ff00) {
            throw new AssertionError("Automatic EPS discovery");
        }
        try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            var reader = ImageIO.getImageReaders(in).next();
            try {
                reader.setInput(in);
                var p = (io.github.carstenartur.postscript.imageio.PostScriptReadParam) reader.getDefaultReadParam();
                p.setDpi(600);
                var image = reader.read(0, p);
                if (image.getWidth() != 4959 || image.getHeight() != 7017
                        || image.getRGB(4000, 6000) != 0xff00ff00) throw new AssertionError();
                System.out.println("PASS EPS " + image.getWidth() + " x " + image.getHeight());
            } finally {
                reader.dispose();
            }
        }
    }
}
