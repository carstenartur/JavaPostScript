// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.imageio;

import java.util.regex.Pattern;
import javax.imageio.IIOException;

/** Metadata view only. ISO-8859-1 maps one byte to one character. */
final class DscSections {
    private static final Pattern START = Pattern.compile("(?:\\A|(?<=[\\r\\n]))%%Begin(Data|Binary):([^\\r\\n]*)(?:\\r\\n|\\r|\\n|\\z)");
    private DscSections() {}

    static String metadata(String source) throws IIOException {
        var matcher = START.matcher(source);
        int start = 0;
        long remaining = 2L * source.length();
        var out = new StringBuilder();
        while (matcher.find(start)) {
            String end = "%%End" + matcher.group(1);
            String specification = matcher.group(2).trim();
            int pos = matcher.end();
            if (!specification.isEmpty()) {
                String[] parts = specification.split("\\s+");
                int count = Integer.parseInt(parts[0]);
                if (count < 0) throw new IIOException("Negative DSC count");
                if ("Lines".equals(parts[parts.length - 1])) {
                    for (int i = 0; i < count && pos < source.length(); i++) {
                        int next = nextLine(source, pos);
                        remaining -= next - pos;
                        if (remaining < 0) throw new IIOException("DSC line scan limit");
                        pos = next;
                    }
                } else {
                    pos = count > source.length() - pos ? source.length() : pos + count;
                }
            }
            // Some generators count decoded bytes, or omit the count altogether.
            // Only recover at an explicit matching end marker on its own line.
            if (pos < source.length() && source.charAt(pos) == '\r') pos++;
            if (pos < source.length() && source.charAt(pos) == '\n') pos++;
            if (!marker(source, pos, end)) {
                pos = matcher.end();
                if (specification.isEmpty()) {
                    // Legacy ImageMagick can append %%EndData to the last hex digit.
                    pos = source.indexOf(end, pos);
                    if (pos < 0 || !marker(source, pos, end)) throw new IIOException("Missing " + end);
                } else {
                    while (pos < source.length() && !marker(source, pos, end)) pos = nextLine(source, pos);
                }
            }
            if (pos == source.length()) throw new IIOException("Missing " + end);
            out.append(source, start, matcher.start()).append("%%Opaque\n");
            start = pos + end.length();
        }
        return start == 0 ? source : out.append(source, start, source.length()).toString();
    }

    private static boolean marker(String source, int pos, String end) {
        int after = pos + end.length();
        return source.startsWith(end, pos) && (after == source.length() || newline(source.charAt(after)));
    }

    private static boolean newline(char c) { return c == '\r' || c == '\n'; }

    private static int nextLine(String text, int pos) {
        while (pos < text.length() && !newline(text.charAt(pos))) pos++;
        if (pos < text.length() && text.charAt(pos) == '\r') pos++;
        if (pos < text.length() && text.charAt(pos) == '\n') pos++;
        return pos;
    }
}
