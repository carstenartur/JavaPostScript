// SPDX-License-Identifier: MIT
package jpsfiji.postscript.imageio;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Verify the host decoder before starting Docker. */
public class CheckPacket {
    public static void main(String[] args) throws IOException {
        var image = IsolatedImporter.decode(new DataInputStream(System.in));
        if (image.getWidth() != 144 || image.getHeight() != 72 || image.getRGB(10,10) != 0xff0000ff)
            throw new AssertionError("Wrong worker raster");
        reject(0, 1, 1, 0);
        reject(RenderWorker.MAGIC, 65535, 65535, 0);
        reject(RenderWorker.MAGIC, -1, 1, 0);
        reject(RenderWorker.MAGIC, 1, 1);
        reject(RenderWorker.MAGIC, 1, 1, 0, 0);
    }

    private static void reject(int... words) {
        var buffer = ByteBuffer.allocate(words.length * 4);
        for (int word : words) buffer.putInt(word);
        try {
            IsolatedImporter.decode(new DataInputStream(new ByteArrayInputStream(buffer.array())));
            throw new AssertionError("Accepted invalid packet");
        } catch (IOException expected) {
            // Expected protocol error.
        }
    }
}
