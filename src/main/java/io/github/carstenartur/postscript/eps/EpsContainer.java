package io.github.carstenartur.postscript.eps;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Objects;

/**
 * Location of the program and opaque preview in an EPS file.
 * Adobe EPSF 3.0, section 5.2, table 1. Offsets refer to the original
 * bytes. Only the PostScript section belongs in an interpreter.
 */
public record EpsContainer(Section postScript, Section wmf, Section tiff) {
    public static final int HEADER_SIZE = 30;
    private static final Section ABSENT = new Section(0, 0);

    /** A half-open byte range. An absent preview has offset and length zero. */
    public record Section(int offset, int length) {
        public Section {
            if (offset < 0 || length < 0 || length > Integer.MAX_VALUE - offset)
                throw new IllegalArgumentException("Invalid EPS section range");
        }

        public boolean present() { return length != 0; }

        /** Copy this section from the same input used to parse the container. */
        public byte[] copyOf(byte[] bytes) {
            Objects.checkFromIndexSize(offset, length, bytes.length);
            return Arrays.copyOfRange(bytes, offset, offset + length);
        }

        private boolean overlaps(Section other) {
            return present() && other.present() && offset < other.offset + other.length
                    && other.offset < offset + length;
        }
    }

    /** Test the four-byte DOS EPS signature without decoding other content. */
    public static boolean isDos(byte[] prefix) {
        return prefix.length >= 4 && prefix[0] == (byte) 0xc5 && prefix[1] == (byte) 0xd0
                && prefix[2] == (byte) 0xd3 && prefix[3] == (byte) 0xc6;
    }

    /**
     * Validate the envelope against a whole-file limit, without retaining its bytes.
     * Plain input is passed through. The caller validates the selected program's
     * type and content. No preview codec runs here.
     */
    public static EpsContainer parse(byte[] bytes, int maxBytes) {
        if (maxBytes <= 0 || bytes.length > maxBytes) throw new IllegalArgumentException("EPS input limit");
        return parseHeader(bytes, bytes.length);
    }

    /**
     * Validate the header without copying the program or preview. Supply at
     * least the first four bytes (all bytes if shorter) and the entire header
     * for DOS EPS. The caller must enforce its own size limit on totalSize.
     */
    public static EpsContainer parseHeader(byte[] prefix, int totalSize) {
        if (totalSize < prefix.length || prefix.length < Math.min(4, totalSize))
            throw new IllegalArgumentException("Invalid EPS prefix size");
        if (!isDos(prefix)) return new EpsContainer(new Section(0, totalSize), ABSENT, ABSENT);
        if (prefix.length < HEADER_SIZE) throw new IllegalArgumentException("Truncated DOS EPS header");
        var header = ByteBuffer.wrap(prefix, 0, HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        int expected = Short.toUnsignedInt(header.getShort(28));
        if (expected != 0xffff) {
            int checksum = 0;
            for (int i = 0; i < 28; i++) checksum ^= Byte.toUnsignedInt(prefix[i]);
            if (checksum != expected) throw new IllegalArgumentException("Invalid DOS EPS checksum");
        }
        var program = section(header, 4, totalSize);
        var metafile = section(header, 12, totalSize);
        var bitmap = section(header, 20, totalSize);
        if (!program.present()) throw new IllegalArgumentException("Missing DOS EPS program");
        if (metafile.present() && bitmap.present())
            throw new IllegalArgumentException("Multiple DOS EPS previews");
        if (program.overlaps(metafile) || program.overlaps(bitmap))
            throw new IllegalArgumentException("Overlapping DOS EPS sections");
        return new EpsContainer(program, metafile, bitmap);
    }

    private static Section section(ByteBuffer header, int field, long size) {
        long offset = Integer.toUnsignedLong(header.getInt(field));
        long length = Integer.toUnsignedLong(header.getInt(field + 4));
        if (offset == 0 && length == 0) return ABSENT;
        if (offset < HEADER_SIZE || length == 0 || offset + length > size)
            throw new IllegalArgumentException("Invalid DOS EPS section range");
        return new Section((int) offset, (int) length);
    }
}
