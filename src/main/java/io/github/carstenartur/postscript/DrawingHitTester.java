package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/** Point queries on an already rendered page. Indices run from front to back. */
public final class DrawingHitTester {
    private DrawingHitTester() {}

    public static List<Integer> at(Page page, Point point, double unitsPerPixel) {
        if (!Double.isFinite(point.x()) || !Double.isFinite(point.y())
                || !Double.isFinite(unitsPerPixel) || unitsPerPixel <= 0)
            throw new IllegalArgumentException("Invalid selection coordinates");
        var hits = new ArrayList<Integer>();
        var work = new Work();
        var drawings = page.drawings();
        for (int i = drawings.size() - 1; i >= 0; i--) {
            work.run();
            var d = drawings.get(i);
            if (inside(d.clip(), point, work) && covers(d, point, unitsPerPixel, work))
                hits.add(i);
        }
        return List.copyOf(hits);
    }

    private static boolean inside(Clip clip, Point p, Work work) {
        for (var c = clip; c != null; c = c.parent()) {
            work.run();
            if (!PathHitTest.contains(c.path(), p, c.evenOdd(), work)) return false;
        }
        return true;
    }

    private static boolean covers(Drawing d, Point p, double pixel, Work work) {
        if (d.raster() != null) {
            var image = d.raster();
            var m = image.imageToPage();
            double determinant = m.a() * m.d() - m.b() * m.c();
            // The same domain as Matrix.inverse(), including signed zero.
            if (!Double.isFinite(determinant) || !(Math.abs(determinant) > 0)) return false;
            var local = m.inverse().apply(p.x(), p.y());
            if (!(local.x() >= 0 && local.y() >= 0 && local.x() < image.width()
                    && local.y() < image.height())) return false;
            int index = (int) local.y() * image.width() + (int) local.x();
            return (image.argb(index, 0) >>> 24) != 0;
        }
        if (d.shading() != null) {
            var sample = d.shading().raster(p.x() - pixel / 2, p.y() - pixel / 2,
                    pixel, pixel, 1, 1, 1_000_000);
            return (sample.argb(0, 0) >>> 24) != 0;
        }
        var path = d.paint() == Paint.STROKE
                ? new PortableStroke(d, 100_000, pixel).outline() : d.path();
        return PathHitTest.contains(path, p, d.paint() == Paint.EVEN_ODD_FILL, work);
    }

    // Queries never spend the program's instruction budget.
    private static final class Work implements Runnable {
        private int remaining = 1_000_000;
        @Override public void run() {
            if (--remaining < 0) throw new IllegalArgumentException("limitcheck: selection geometry");
        }
    }
}
