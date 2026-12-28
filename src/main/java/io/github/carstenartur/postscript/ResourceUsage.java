package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import io.github.carstenartur.postscript.ExecutionProfile.Resource;
import io.github.carstenartur.postscript.Interpreter.Name;
import io.github.carstenartur.postscript.Interpreter.Opcode;

/** Inspect resolved operators, never scan names in the source or execute a
 * second lookup. Keep only bounded labels, not dictionary keys or image data. */
final class ResourceUsage {
    private static final int LIMIT = 512;
    private static final int LABEL = 96;
    private record Key(String kind, String name, String resolution) {}
    private static final class Usage {
        final int offset;
        int count;
        Usage(int offset) { this.offset = offset; }
    }

    private final Map<Key,Usage> counts = new LinkedHashMap<>();
    private boolean truncated;
    private String pendingFont;
    private int fontOffset;
    private boolean selecting;
    private final Predicate<Object> restricted;

    ResourceUsage(Predicate<Object> restricted) {
        this.restricted = restricted;
    }

    private boolean visible(Object value) {
        return value != null && !restricted.test(value);
    }

    private void add(String kind, String name, String resolved, int offset) {
        var key = new Key(kind, name, resolved);
        var usage = counts.get(key);
        if (usage == null) {
            if (counts.size() >= LIMIT) {
                truncated = true;
                return;
            }
            usage = new Usage(offset);
            counts.put(key, usage);
        }
        usage.count++;
    }

    private String label(Object value) {
        if (value == null) return "(unnamed)";
        if (!visible(value)) return "(restricted)";
        if (value instanceof PsString s) {
            if (s.length() <= LABEL) return s.toString();
            truncated = true;
            return s.prefix(LABEL).toString() + "…";
        }
        String text = switch (value) {
            case Name name -> name.text();
            case String str -> str;
            case Number number -> number.toString();
            default -> "(unnamed)";
        };
        if (text.length() <= LABEL) return text;
        truncated = true;
        return text.substring(0, LABEL) + "…";
    }

    private String field(Object object, String key) {
        if (object instanceof Map<?,?> dict && visible(dict)) return label(dict.get(key));
        return label(object);
    }

    private static Object at(OperandStack stack, int depth) {
        return depth >= 0 && depth < stack.size() ? stack.inspect(depth) : null;
    }

    private void font(Object requested, int offset, boolean select) {
        pendingFont = label(requested);
        fontOffset = offset;
        selecting = select;
    }

    // findfont returns a dictionary. selectfont instead replaces the current
    // font. Neither executes a PostScript callback during resolution.
    void settle(OperandStack stack, Object currentFont, boolean failed) {
        if (pendingFont == null) return;
        Object actual = selecting ? currentFont : at(stack, 0);
        String resolved = failed || !(actual instanceof Map<?,?>) ? "(unresolved)" : field(actual, "FontName");
        add("Font", pendingFont, resolved, fontOffset);
        pendingFont = null;
    }

    void observe(Opcode op, int offset, OperandStack stack, Object currentFont, GraphicsState graphics) {
        if (op == null) return;
        switch (op) {
            case FINDFONT -> font(at(stack, 0), offset, false);
            case SELECTFONT -> font(at(stack, 1), offset, true);
            case SETFONT -> add("Set font", field(at(stack, 0), "FontName"), "", offset);
            case SHOW, ASHOW, WIDTHSHOW, AWIDTHSHOW, XSHOW, YSHOW, XYSHOW, GLYPHSHOW, KSHOW ->
                add("Text", field(currentFont, "FontName"), "", offset);
            case STRINGWIDTH -> add("Measure", field(currentFont, "FontName"), "", offset);
            case CHARPATH -> add("Outlines", field(currentFont, "FontName"), "", offset);
            case FINDRESOURCE -> {
                String category = label(at(stack, 0));
                if (category.equals("Font")) font(at(stack, 1), offset, false);
                else add(category, label(at(stack, 1)), "", offset);
            }
            case FINDENCODING -> add("Encoding", label(at(stack, 0)), "", offset);
            case USECMAP -> add("CMap", label(at(stack, 0)), "", offset);
            case COMPOSEFONT -> add("CMap", field(at(stack, 1), "CMapName"), "", offset);
            case SETCOLOR, SETPATTERN -> {
                if (op == Opcode.SETPATTERN || graphics.patternSpace())
                    add("Pattern", field(at(stack, 0), "PatternName"), "", offset);
            }
            case EXECFORM -> add("Form", field(at(stack, 0), "FormName"), "", offset);
            case SHFILL -> add("Shading", field(at(stack, 0), "ShadingType"), "", offset);
            case IMAGE, COLORIMAGE, IMAGEMASK -> add("Image", image(op, stack), "", offset);
            default -> { /* no resource request */ }
        }
    }

    private String image(Opcode op, OperandStack stack) {
        Object top = at(stack, 0);
        Object width;
        Object height;
        if (top instanceof Map<?,?> dict) {
            if (!visible(dict)) return op.text;
            width = dict.get("Width");
            height = dict.get("Height");
        } else {
            int depth = 4;
            if (op == Opcode.COLORIMAGE) {
                int planes = Boolean.TRUE.equals(at(stack, 1)) && top instanceof Number n ? n.intValue() : 1;
                if (planes < 1 || planes > 4) return op.text;
                depth = 5 + planes;
            }
            width = at(stack, depth);
            height = at(stack, depth - 1);
        }
        if (width instanceof Number w && height instanceof Number h)
            return op.text + " " + w.intValue() + " × " + h.intValue();
        return op.text;
    }

    List<Resource> entries() {
        var result = new ArrayList<Resource>(counts.size());
        counts.forEach((key, usage) -> result.add(new Resource(key.kind(), key.name(),
                key.resolution(), usage.offset, usage.count)));
        return result;
    }

    boolean truncated() { return truncated; }
}
