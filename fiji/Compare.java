// SPDX-License-Identifier: MIT
import com.github.luben.zstd.ZstdInputStream;
import io.github.carstenartur.postscript.imageio.PostScriptImporter;
import io.github.carstenartur.postscript.render.Viewport;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Local benchmark only. No Bio-Formats code is linked into the plugin. */
public class Compare {
    public static void main(String[] args) throws Exception {
        Path base = Path.of(args[0]);
        for (String line : Files.readAllLines(base.resolve("cases72.tsv"))) {
            var row = line.split("\t");
            if (Integer.parseInt(row[0]) % Integer.parseInt(args[2]) != Integer.parseInt(args[1])) continue;
            var file = base.resolve("ps/" + row[1] + ".ps");
            int w = extent(row[4]), h = extent(row[5]);
            String bio = Boolean.getBoolean("skipBio") ? "-" : probe(file);
            String result;
            try {
                Viewport area = Boolean.getBoolean("manifestViewport")
                        ? new Viewport(Integer.parseInt(row[2]), Integer.parseInt(row[3]),
                                Integer.parseInt(row[4]), Integer.parseInt(row[5])) : null;
                var image = Boolean.getBoolean("large") ? PostScriptImporter.openLarge(file, 600, 1, area)
                        : PostScriptImporter.open(file, 600, 1);
                result = image.getWidth() + "x" + image.getHeight();
                if (image.getWidth() == w && image.getHeight() == h) {
                    var path = base.resolve("gs/600-" + row[1] + ".zst");
                    try (var in = new ZstdInputStream(Files.newInputStream(path))) {
                        var pixels = (int[]) image.getStack().getPixels(1);
                        byte[] rgb = new byte[3*w];
                        long error = 0, ink = 0, mass = 0;
                        for (int y = 0; y < h; y++) {
                            if (in.readNBytes(rgb,0,rgb.length) != rgb.length) throw new java.io.EOFException();
                            for (int x = 0, j = 0; x < w; x++) {
                                int p = pixels[y*w+x];
                                for (int k = 16; k >= 0; k -= 8) {
                                    int value = rgb[j++] & 255;
                                    int channel = p >>> k & 255;
                                    error += Math.abs(channel - value);
                                    mass += 255 - channel;
                                    ink += 255 - value;
                                }
                            }
                        }
                        if (in.read() != -1) throw new java.io.IOException("Long reference");
                        if (mass == 0) throw new java.io.IOException("Blank output");
                        result += "\t" + error + "\t" + ink;
                    }
                }
            } catch (Exception | OutOfMemoryError ex) { result = ex.getClass().getSimpleName();
                if (ex.getMessage() != null) result += ": " + ex.getMessage().split("[\\r\\n]")[0];
                if (ex.getCause() != null) result += " " + ex.getCause().getClass().getSimpleName()
                        + ": " + String.valueOf(ex.getCause().getMessage()).split(" \\[|[\\r\\n]")[0]; }
            System.out.println(row[0]+"\t"+bio+"\t"+w+"x"+h+"\t"+result);
        }
    }
    private static Process child;
    private static java.io.BufferedReader responses;
    private static String probe(Path file) throws Exception {
        if (child == null || !child.isAlive()) {
            child = new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
                    "-Xmx580m","-XX:ActiveProcessorCount=1","-Djava.awt.headless=true",
                    "-cp",System.getProperty("java.class.path"),"BioProbe")
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            responses = child.inputReader(java.nio.charset.StandardCharsets.UTF_8);
        }
        var process = child;
        var response = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                for (String line; (line = responses.readLine()) != null;)
                    if (line.startsWith("BIO ")) return line.substring(4);
            } catch (java.io.IOException ignored) { /* process terminated */ }
            return "WorkerExit";
        });
        process.getOutputStream().write((file+"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        process.getOutputStream().flush();
        try { return response.get(8, TimeUnit.SECONDS); }
        catch (java.util.concurrent.TimeoutException e) {
            process.destroyForcibly().waitFor();
            response.join();
            return "Timeout";
        }
    }

    static int extent(String points) { return (Integer.parseInt(points)*25+2)/3; }
}
