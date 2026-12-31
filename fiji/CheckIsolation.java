// SPDX-License-Identifier: MIT
import java.nio.file.Path;
import jpsfiji.postscript.imageio.IsolatedImporter;

public class CheckIsolation {
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.out.println(IsolatedImporter.IMAGE);
            return;
        }
        var image = IsolatedImporter.open(Path.of(args[0]), 144, 2);
        if (image.getWidth() != 144 || image.getHeight() != 72
                || (image.getProcessor().getPixel(10,10) & 0xffffff) != 255)
            throw new AssertionError("Expected blue second page");
    }
}
