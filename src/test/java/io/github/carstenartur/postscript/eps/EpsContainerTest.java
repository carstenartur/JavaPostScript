package io.github.carstenartur.postscript.eps;

import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.render.Viewport;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class EpsContainerTest {
    private static final String EPS = "%!PS-Adobe-3.0 EPSF-3.0\r\n"
            + "%%BoundingBox: 100 200 300 320\r\n%%EndComments\r\n"
            + "120 220 moveto 280 300 lineto stroke\n";
    private static final int HEADER = 30;
    private final Interpreter vm = new Interpreter(10000);
    @TempDir Path temp;

    // Original synthetic EPSF 3.0 §5.2 fixtures. Preview bytes are deliberately
    // opaque. Executing a preview would raise undefined or alter the page.
    private static byte[] wrap(String source, boolean tiff) {
        byte[] ps = source.getBytes(StandardCharsets.ISO_8859_1);
        byte[] preview = "badPreview\n%%BeginBinary: 3\n".getBytes(StandardCharsets.US_ASCII);
        var b = ByteBuffer.allocate(HEADER + ps.length + preview.length).order(ByteOrder.LITTLE_ENDIAN);
        int programAt = tiff ? HEADER : HEADER + preview.length;
        int previewAt = tiff ? HEADER + ps.length : HEADER;
        int field = tiff ? 20 : 12;
        b.putInt(0, 0xc6d3d0c5).putInt(4, programAt).putInt(8, ps.length);
        b.putInt(field, previewAt).putInt(field + 4, preview.length).putShort(28, (short) 0xffff);
        b.put(programAt, ps).put(previewAt, preview);
        return b.array();
    }

    @Test void orderAndPreviewAreIndependentOfProgramAndBounds() throws Exception {
        for (boolean tiff : new boolean[]{true, false}) {
            byte[] data = wrap(EPS, tiff);
            var container = EpsContainer.parse(data, data.length);
            assertEquals(container, EpsContainer.parseHeader(Arrays.copyOf(data, HEADER), data.length));
            assertEquals(tiff, container.tiff().present());
            assertEquals(!tiff, container.wmf().present());
            var preview = tiff ? container.tiff() : container.wmf();
            assertEquals("badPreview\n%%BeginBinary: 3\n",
                    new String(preview.copyOf(data), StandardCharsets.US_ASCII));
            assertArrayEquals(EPS.getBytes(StandardCharsets.ISO_8859_1), container.postScript().copyOf(data));
            var reader = new EpsReader(vm, data.length);
            var doc = reader.readStreaming(data);
            assertEquals(EPS, doc.source());
            assertEquals(new Viewport(100, 200, 200, 120), doc.viewport());
            assertEquals(1, doc.interpret(vm).drawings().size());
            assertEquals(doc.interpret(vm), reader.read(data).interpret(vm));
            assertEquals(doc, reader.readStreaming(new ByteArrayInputStream(data)));
            var disk = reader.readStreaming(Files.write(temp.resolve("wrapped.eps"), data));
            assertEquals(doc.viewport(), disk.viewport());
            assertEquals(doc.interpret(vm), disk.interpret(vm));
        }
    }

    @Test void currentfileStopsExactlyAtTheEndOfTheProgram() throws Exception {
        String source = EPS + "/probe {currentfile read {pop unexpectedByte} if} def probe\n";
        byte[] data = wrap(source, true);
        var reader = new EpsReader(vm, data.length);
        var file = reader.readStreaming(Files.write(temp.resolve("probe.eps"), data));
        assertEquals(1, file.interpret(vm).drawings().size());
        assertEquals(reader.readStreaming(data).interpret(vm), file.interpret(vm));
    }

    @Test void countsPreviewAgainstLimitsAndRevalidatesTheSecondPass() throws Exception {
        byte[] data = wrap(EPS, true);
        var path = Files.write(temp.resolve("limit.eps"), data);
        var small = new EpsReader(vm, data.length - 1);
        assertThrows(IllegalArgumentException.class, () -> small.readStreaming(data));
        assertThrows(IllegalArgumentException.class, () -> small.readStreaming(path));
        assertThrows(IllegalArgumentException.class, () -> small.readStreaming(new ByteArrayInputStream(data)));
        var disk = new EpsReader(vm, data.length).readStreaming(path);
        Files.write(path, Arrays.copyOf(data, data.length - 1));
        assertThrows(IllegalArgumentException.class, () -> disk.interpret(vm));
    }

    @Test void checksumAndAbsentPreviews() {
        // C5 xor D0 xor D3 xor C6 xor 1E xor 02 = 1C.
        byte[] data = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0xc6d3d0c5).putInt(30).putInt(2).putShort(28, (short) 0x1c).array();
        var container = EpsContainer.parse(data, data.length);
        assertFalse(container.wmf().present());
        assertFalse(container.tiff().present());
        assertEquals(new EpsContainer.Section(30, 2), container.postScript());
        data[28]++;
        reject(data);
        byte[] plain = EPS.getBytes(StandardCharsets.ISO_8859_1);
        assertFalse(EpsContainer.isDos(plain));
        assertArrayEquals(plain, EpsContainer.parse(plain, plain.length).postScript().copyOf(plain));
    }

    @Test void rejectsTruncationUnsignedOverflowAndAmbiguousRanges() {
        byte[] valid = wrap(EPS, true);
        for (int n = 4; n < valid.length; n++) reject(Arrays.copyOf(valid, n));
        for (int[] patch : new int[][]{
                {4, 29}, {4, -1}, {8, 0}, {8, Integer.MAX_VALUE}, {20, 0}, {20, 30},
                {24, 0}, {24, -1}, {12, 31}, {16, 1}}) {
            var bytes = ByteBuffer.wrap(valid.clone()).order(ByteOrder.LITTLE_ENDIAN);
            reject(bytes.putInt(patch[0], patch[1]).array());
        }
        var both = ByteBuffer.wrap(valid.clone()).order(ByteOrder.LITTLE_ENDIAN);
        reject(both.putInt(12, both.getInt(20)).putInt(16, 1).array());
        assertThrows(IllegalArgumentException.class, () -> EpsContainer.parseHeader(new byte[2], 100));
        assertThrows(IllegalArgumentException.class, () -> EpsContainer.parseHeader(valid, valid.length - 1));
    }

    private static void reject(byte[] data) {
        assertThrows(IllegalArgumentException.class, () -> EpsContainer.parse(data, data.length));
    }
}
