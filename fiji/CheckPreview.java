// SPDX-License-Identifier: MIT
package jpsfiji.postscript.imageio;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;

/** Publish the sample as rendered by the installed Fiji worker. */
public final class CheckPreview {
    public static void main(String[] args) throws IOException {
        var image = IsolatedImporter.decode(new DataInputStream(System.in));
        if (image.getWidth() != 288 || image.getHeight() != 144
                || image.getRGB(72, 72) != 0xff000000
                || !ImageIO.write(image, "png", new File(args[0]))) {
            throw new IOException("Invalid ruler preview");
        }
    }
}
