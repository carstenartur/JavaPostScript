package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.postscript.ExecutionProfile;

/** One bounded JSON header preceding the existing debug frame. Avoid
 * reflection and dynamic object keys on both TeaVM targets. */
final class ProfileOutput {
    private ProfileOutput() {}

    static String header(ExecutionProfile profile) {
        var m = profile.memory();
        var out = new StringBuilder("{\"budget\":").append(profile.budget())
                .append(",\"work\":").append(profile.work())
                .append(",\"elapsedNanos\":").append(profile.elapsedNanos())
                .append(",\"drawings\":").append(profile.frame().page().drawings().size())
                .append(",\"localVm\":").append(m.localVm())
                .append(",\"globalVm\":").append(m.globalVm())
                .append(",\"peakVm\":").append(m.peakVm())
                .append(",\"peakOffset\":").append(m.peakOffset())
                .append(",\"vmLimit\":").append(m.vmLimit())
                .append(",\"localLimit\":").append(m.localLimit())
                .append(",\"globalLimit\":").append(m.globalLimit())
                .append(",\"peakStack\":").append(m.peakStack())
                .append(",\"glyphBytes\":").append(m.glyphBytes())
                .append(",\"glyphLimit\":").append(m.glyphLimit())
                .append(",\"pathBytes\":").append(m.pathBytes())
                .append(",\"pathLimit\":").append(m.pathLimit())
                .append(",\"truncated\":").append(profile.truncated())
                .append(",\"reason\":");
        quote(out, profile.reason());
        out.append(",\"pathsTruncated\":").append(profile.pathsTruncated()).append(",\"paths\":[");
        for (int i=0; i<profile.paths().size(); i++) {
            var path=profile.paths().get(i);
            if (i>0) out.append(',');
            out.append('[').append(path.parent()).append(',').append(path.procedure()).append(',')
                    .append(path.selfWork()).append(',').append(path.selfNanos()).append(']');
        }
        out.append("],\"timeline\":[");
        for (int i=0; i<profile.timeline().size(); i++) {
            var point=profile.timeline().get(i);
            if (i>0) out.append(',');
            out.append('[').append(point.work()).append(',').append(point.vm()).append(',')
                    .append(point.offset()).append(']');
        }
        out.append("],\"objects\":[");
        ProfileBoxes.append(out, profile);
        out.append("],\"lines\":[");
        boolean comma = false;
        for (var line : profile.lines()) {
            if (comma) out.append(',');
            comma = true;
            out.append("{\"line\":").append(line.line()).append(",\"offset\":").append(line.offset())
                    .append(",\"hits\":").append(line.hits()).append(",\"work\":").append(line.work())
                    .append(",\"elapsedNanos\":").append(line.elapsedNanos())
                    .append(",\"growth\":").append(line.growth())
                    .append(",\"released\":").append(line.released()).append('}');
        }
        hotspots(out.append("],\"procedures\":["), profile.procedures());
        hotspots(out.append("],\"operators\":["), profile.operators());
        out.append("],\"resources\":[");
        comma = false;
        for (var entry : profile.resources()) {
            if (comma) out.append(',');
            comma = true;
            quote(out.append("{\"kind\":"), entry.kind());
            quote(out.append(",\"name\":"), entry.name());
            quote(out.append(",\"resolved\":"), entry.resolved());
            out.append(",\"offset\":").append(entry.offset()).append(",\"count\":").append(entry.count()).append('}');
        }
        return out.append("],\"graphics\":").append(profile.graphicsJson()).append("}\n").toString();
    }

    private static void hotspots(StringBuilder out, java.util.List<ExecutionProfile.Hotspot> entries) {
        boolean comma = false;
        for (var entry : entries) {
            if (comma) out.append(',');
            comma = true;
            quote(out.append("{\"name\":"), entry.name());
            out.append(",\"offset\":").append(entry.offset()).append(",\"calls\":").append(entry.calls())
                    .append(",\"selfWork\":").append(entry.selfWork())
                    .append(",\"inclusiveWork\":").append(entry.inclusiveWork())
                    .append(",\"selfNanos\":").append(entry.selfNanos())
                    .append(",\"inclusiveNanos\":").append(entry.inclusiveNanos()).append('}');
        }
    }

    private static void quote(StringBuilder out, String text) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 32 || c > 126) {
                out.append("\\u");
                for (int shift = 12; shift >= 0; shift -= 4)
                    out.append("0123456789abcdef".charAt((c >> shift) & 15));
            } else {
                if (c == '"' || c == '\\') out.append('\\');
                out.append(c);
            }
        }
        out.append('"');
    }
}
