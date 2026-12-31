// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.imageio;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Container entry point. No host paths, Java serialization or ImageJ API. */
public final class RenderWorker {
    static final int MAGIC = 0x4a505331;

    public static void main(String[] args) throws Exception {
        var reader = new PostScriptReader(new PostScriptReaderSpi(), ImportProfile.ISOLATED);
        try (var in = new MemoryCacheImageInputStream(System.in);
             var out = new DataOutputStream(new BufferedOutputStream(System.out))) {
            reader.setInput(in);
            var param = reader.getDefaultReadParam();
            param.setDpi(Integer.parseInt(args[0]));
            var image = reader.read(Integer.parseInt(args[1]) - 1, param);
            out.writeInt(MAGIC);
            out.writeInt(image.getWidth());
            out.writeInt(image.getHeight());
            for (int y = 0; y < image.getHeight(); y++)
                for (int x = 0; x < image.getWidth(); x++)
                    out.writeInt(image.getRGB(x, y));
        } finally {
            reader.dispose();
        }
    }
}
