// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.render;

/** Compile-time switch for hosts without the Java 25 incubator module.
 * The scalar path is always selected in this build. */
final class VectorRgb {
    static final boolean AVAILABLE = false;
    private VectorRgb() {}
    static int convert(int[] pixels, int offset, byte[] row) { throw new AssertionError(); }
    static int pack(int[] pixels, int count, byte[] bytes, int offset) { throw new AssertionError(); }
    static void expand(java.nio.ByteBuffer samples, int components, int[] pixels) { throw new AssertionError(); }
}
