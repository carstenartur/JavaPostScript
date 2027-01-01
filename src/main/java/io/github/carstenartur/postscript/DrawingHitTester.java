package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Point queries on an already rendered page. Indices run from front to back.
 *
 * PLRM §§4.4.2 and 4.5.2 define clipping and fill rules. The debugger applies them to retained
 * marks and chooses its own region sampling grid.
 */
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
            var d = drawings.get(i);
            if (hit(d, point, unitsPerPixel, work)) hits.add(i);
        }
        return List.copyOf(hits);
    }

    private static boolean hit(Drawing drawing, Point point, double pixel, Work work) {
        work.run();
        return inside(drawing.clip(), point, work) && covers(drawing, point, pixel, work);
    }

    /** A single auxiliary geometry budget, shared by every probe in a replay. */
    static final class Probe {
        private final Work work = new Work();
        private final Point[] points;
        private final double pixel;
        private static final int GRID = 5;

        static double[] parse(String argument, boolean region) {
            String[] fields = argument.split(",", -1);
            int size = region ? 4 : 2;
            if (fields.length != size && fields.length != size + 1)
                throw new IllegalArgumentException(region ? "Use x,y,width,height" : "Use x,y");
            double[] values = new double[size + 1];
            values[size] = 1;
            for (int i = 0; i < fields.length; i++) {
                double value = Double.parseDouble(fields[i].trim());
                if (!Double.isFinite(value) || i >= 2 && value <= 0)
                    throw new IllegalArgumentException("Invalid breakpoint coordinates or size");
                values[i] = value;
            }
            if (region && (!Double.isFinite(values[0]+values[2]) || !Double.isFinite(values[1]+values[3])))
                throw new IllegalArgumentException("Region exceeds coordinate range");
            return values;
        }

        Probe(String argument, boolean region) {
            var coordinates = parse(argument, region);
            pixel = coordinates[coordinates.length - 1];
            if (!region) {
                points = new Point[] {new Point(coordinates[0], coordinates[1])};
            } else {
                points = new Point[GRID * GRID];
                for (int y = 0; y < GRID; y++) {
                    for (int x = 0; x < GRID; x++) {
                        points[y * GRID + x] = new Point(
                                coordinates[0] + (x + .5) / GRID * coordinates[2],
                                coordinates[1] + (y + .5) / GRID * coordinates[3]);
                    }
                }
            }
        }

        boolean matches(GraphicsState graphics, int first) {
            for (int i = first; i < graphics.drawingCount(); i++)
                for (Point point : points)
                    if (hit(graphics.drawing(i), point, pixel, work)) return true;
            return false;
        }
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
