package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;

/** Byte-oriented CIDFontType 0 data. Adobe Technical Note 5014, pp. 32–33 and 39–41. */
final class CidData {
    private CidData() {}

    // The scanner has already consumed the separator after StartData.
    static void read(Lexer.Cursor source, PsString output, String encoding, Runnable tick) {
        switch (encoding) {
            case "Binary" -> {
                for (int i = 0; i < output.length(); i++) {
                    tick.run();
                    int value = source.readByte();
                    if (value < 0) throw new IllegalArgumentException("ioerror: truncated binary font data");
                    output.set(i, value);
                }
            }
            case "Hex" -> readHex(source, output, tick);
            default -> throw new IllegalArgumentException("rangecheck: CID encoding");
        }
    }

    private static void readHex(Lexer.Cursor source, PsString output, Runnable tick) {
        int written = 0;
        int pending = -1;
        while (true) {
            tick.run();
            int b = source.readByte();
            if (b == '>') {
                if (pending >= 0) output.set(written++, pending << 4);
                if (written != output.length()) throw new IllegalArgumentException("ioerror: short CID hex");
                return;
            }
            if (b < 0) throw new IllegalArgumentException("ioerror: missing CID hex terminator");
            if (Lexer.space((char) b)) continue;
            int digit = Lexer.hexDigit(b);
            if (digit < 0 || written == output.length())
                throw new IllegalArgumentException("ioerror: invalid CID hex data");
            if (pending < 0) {
                pending = digit;
            } else {
                output.set(written++, (pending << 4) | digit);
                pending = -1;
            }
        }
    }

    // Figure 5. Validate every absolute boundary, including the sentinel, before slicing.
    static List<String> subroutines(String data, int offset, int width, int count, Runnable tick) {
        if (width < 1 || width > 4 || offset < 0 || count < 0 || count > 65535
                || (count + 1L) * width > data.length() - offset)
            throw new IllegalArgumentException("invalidfont: truncated SubrMap");
        int[] boundaries = new int[count + 1];
        int cursor = offset;
        for (int i = 0; i < boundaries.length; i++) {
            tick.run();
            long position = 0;
            for (int n = 0; n < width; n++)
                position = (position << 8) | (data.charAt(cursor++) & 0xff);
            if (position > data.length() || (i > 0 && position < boundaries[i - 1]))
                throw new IllegalArgumentException("invalidfont: SubrMap bounds");
            boundaries[i] = (int) position;
        }
        var result = new ArrayList<String>(count);
        for (int i = 0; i < count; i++)
            result.add(data.substring(boundaries[i], boundaries[i + 1]));
        return List.copyOf(result);
    }
}
