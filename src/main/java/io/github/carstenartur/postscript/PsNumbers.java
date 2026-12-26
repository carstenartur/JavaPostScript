package io.github.carstenartur.postscript;

/** Exact PostScript comparisons. Both signs of zero denote the same number. */
final class PsNumbers {
    private PsNumbers() {}
    static boolean equal(double left, double right) {
        return !Double.isNaN(left) && Double.compare(left + 0.0, right + 0.0) == 0;
    }
    static boolean integral(double value) {
        return Double.isFinite(value) && Double.compare(value, Math.rint(value)) == 0;
    }
}
