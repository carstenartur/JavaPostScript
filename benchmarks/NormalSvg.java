import io.github.carstenartur.postscript.render.PortableSvg;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** One warm JVM per revision. Only the ordinary PortableSvg entry point is timed. */
public final class NormalSvg {
    private NormalSvg() {}

    private static String render(String source) {
        return PortableSvg.render(source, 100000, 0, 0, 480, 480);
    }

    public static void main(String[] sources) throws Exception {
        var meter = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        var reference = new String[sources.length];
        for (int i = 0; i < sources.length; i++) {
            reference[i] = render(sources[i]);
            System.out.println(Base64.getEncoder().encodeToString(reference[i].getBytes(StandardCharsets.UTF_8)));
        }

        var requests = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.US_ASCII));
        for (String line; (line = requests.readLine()) != null;) {
            var results = new String[Integer.parseInt(line) * sources.length];
            long bytes = meter.getCurrentThreadAllocatedBytes();
            long cpu = meter.getCurrentThreadCpuTime();
            long wall = System.nanoTime();
            for (int i = 0; i < results.length; i++) {
                results[i] = render(sources[i % sources.length]);
            }
            wall = System.nanoTime() - wall;
            cpu = meter.getCurrentThreadCpuTime() - cpu;
            bytes = meter.getCurrentThreadAllocatedBytes() - bytes;
            for (int i = 0; i < results.length; i++) {
                if (!results[i].equals(reference[i % sources.length])) {
                    throw new AssertionError("Inconsistent SVG at " + i);
                }
            }
            System.out.println(cpu + " " + wall + " " + bytes);
        }
    }
}
