// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.imageio;

import ij.IJ;
import ij.ImagePlus;
import ij.gui.GenericDialog;
import ij.io.OpenDialog;
import ij.plugin.PlugIn;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Only the container interprets the input. Never fall back to in-process import. */
public final class IsolatedImporter implements PlugIn {
    public static final String IMAGE = "eclipse-temurin:21-jre-jammy@sha256:c49679030e6d840bd2ec87f6f0fe4bef44f788db4b80128c2b09f71563aa1a7f";
    private static final String DOCKER = "/usr/bin/docker";
    private static final String HOST = "--host=unix:///var/run/docker.sock";

    @Override public void run(String arg) {
        String path = new OpenDialog("Isolated PS or EPS", arg).getPath();
        if (path == null) return;
        var dialog = new GenericDialog("Isolated import (local Linux Docker)");
        dialog.addNumericField("Resolution (dpi)", 144, 0);
        dialog.addNumericField("Page", 1, 0);
        dialog.showDialog();
        if (dialog.wasCanceled()) return;
        try {
            open(Path.of(path), (int) dialog.getNextNumber(), (int) dialog.getNextNumber()).show();
        } catch (Exception ex) {
            IJ.handleException(ex);
        }
    }

    public static ImagePlus open(Path file, int dpi, int page) throws Exception {
        if (dpi < 1 || dpi > 1200 || page < 1 || page > PostScriptReader.MAX_PAGES)
            throw new IllegalArgumentException("Invalid resolution or page");
        Path jar = Path.of(IsolatedImporter.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
        if (!Files.isRegularFile(jar) || jar.toString().contains(",") || jar.toString().contains("\""))
            throw new IOException("Install the plugin JAR in a path without commas or quotes");
        if (!Files.isRegularFile(file)) throw new IOException("Expected a regular file");
        byte[] source;
        try (var in = Files.newInputStream(file)) {
            source = in.readNBytes(PostScriptReader.MAX_BYTES + 1);
            if (source.length > PostScriptReader.MAX_BYTES) throw new IOException("File too large");
        }
        String name = "jps-" + UUID.randomUUID();
        Process process = new ProcessBuilder(DOCKER, HOST, "run", "--rm", "--name", name, "-i",
                "--pull=never", "--network=none", "--read-only", "--cap-drop=ALL",
                "--security-opt=no-new-privileges", "--pids-limit=64", "--memory=768m",
                "--memory-swap=768m", "--cpus=1", "--user=65534:65534",
                "--tmpfs", "/tmp:rw,noexec,nosuid,size=32m",
                "--mount", "type=bind,src=" + jar + ",dst=/plugin.jar,readonly",
                "--entrypoint", "/usr/bin/timeout", IMAGE, "-k", "2", "35",
                "/opt/java/openjdk/bin/java", "-XX:-UsePerfData", "-Xmx480m",
                "-Djava.awt.headless=true", "-cp", "/plugin.jar", RenderWorker.class.getName(),
                Integer.toString(dpi), Integer.toString(page))
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        var task = new FutureTask<>(() -> {
            try (var out = process.getOutputStream()) { out.write(source); }
            try (var input = new DataInputStream(new BufferedInputStream(process.getInputStream()))) {
                BufferedImage image = decode(input);
                if (process.waitFor() != 0) throw new IOException("Worker failed");
                return image;
            }
        });
        Thread.ofVirtual().start(task);
        BufferedImage image;
        try {
            image = task.get(50, TimeUnit.SECONDS);
        } catch (Exception ex) {
            task.cancel(true);
            process.destroyForcibly();
            var cleanup = new ProcessBuilder(DOCKER, HOST, "rm", "-f", name).start();
            if (!cleanup.waitFor(5, TimeUnit.SECONDS)) cleanup.destroyForcibly();
            throw new IOException("Isolated import failed. Check Docker, the pinned image and input limits.", ex);
        }
        var result = new ImagePlus(file.getFileName().toString(), PostScriptImporter.rgb(image, Color.WHITE));
        var calibration = result.getCalibration();
        calibration.setUnit("inch");
        calibration.pixelWidth = calibration.pixelHeight = 1.0 / dpi;
        result.setProperty("Info", "Isolated PS/EPS page " + page + " at " + dpi + " dpi on white");
        return result;
    }

    static BufferedImage decode(DataInputStream in) throws IOException {
        if (in.readInt() != RenderWorker.MAGIC) throw new IOException("Invalid worker response");
        int w = in.readInt(), h = in.readInt();
        if (w < 1 || h < 1 || w > 65535 || h > 65535 || (long) w * h > PostScriptReader.PIXELS)
            throw new IOException("Invalid dimensions");
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < pixels.length; i++) pixels[i] = in.readInt();
        if (in.read() != -1) throw new IOException("Trailing pixel data");
        return image;
    }
}
