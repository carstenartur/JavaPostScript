// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.browser;

import io.github.carstenartur.postscript.DebugSession;
import io.github.carstenartur.postscript.OperandTrace;
import java.util.Map;
import static io.github.carstenartur.postscript.browser.ProfileOutput.quote;

/** Versioned, data-only transport. No JSON value here contains executable source or markup. */
final class DebugOutput {
    private DebugOutput(){}

    static String header(DebugSession.Stop stop) {
        var v=stop.trace();
        var out=new StringBuilder(2048).append("{\"version\":1,\"resumed\":").append(stop.resumed())
                .append(",\"step\":").append(v.step()).append(",\"offset\":").append(v.offset())
                .append(",\"beforeCount\":").append(v.beforeCount()).append(",\"afterCount\":").append(v.afterCount())
                .append(",\"truncated\":").append(v.before().truncated() || v.after().truncated())
                .append(",\"eventsTruncated\":").append(v.eventsTruncated());
        quote(out.append(",\"op\":"),v.op());
        quote(out.append(",\"reason\":"),v.reason());
        entries(out.append(",\"before\":"),v.before());
        entries(out.append(",\"after\":"),v.after());
        var b=v.binding();
        quote(out.append(",\"binding\":{\"name\":"),b.name());
        quote(out.append(",\"scope\":"),b.scope());
        quote(out.append(",\"value\":"),b.value());
        out.append(",\"offset\":").append(b.offset()).append("},\"events\":[");
        boolean comma=false;
        for(var e:v.events()){
            if(comma)out.append(',');
            comma=true;
            quote(out.append("{\"kind\":"),e.kind());
            quote(out.append(",\"name\":"),e.name());
            quote(out.append(",\"scope\":"),e.scope());
            quote(out.append(",\"before\":"),e.before());
            quote(out.append(",\"after\":"),e.after());
            out.append(",\"offset\":").append(e.offset()).append(",\"step\":").append(e.step())
                    .append(",\"object\":").append(e.object()).append('}');
        }
        out.append(']');
        group(out,"memory",v.memory());
        group(out,"graphics",v.graphics());
        group(out,"fonts",v.fonts());
        group(out,"input",v.input());
        group(out,"error",v.error());
        return out.append(",\"marks\":").append(stop.drawings().size()).append("}\n").toString();
    }

    private static void group(StringBuilder out,String name,Map<String,String> values) {
        quote(out.append(','),name);
        out.append(":{");
        boolean comma=false;
        for(var e:values.entrySet()){
            if(comma)out.append(',');
            comma=true;
            quote(out,e.getKey());
            quote(out.append(':'),e.getValue());
        }
        out.append('}');
    }

    private static void entries(StringBuilder out,OperandTrace.Snapshot snapshot) {
        out.append('[');
        boolean comma=false;
        for(var e:snapshot.entries()){
            if(comma)out.append(',');
            comma=true;
            out.append("{\"id\":").append(e.id()).append(",\"object\":").append(e.objectId())
                    .append(",\"storage\":").append(e.storageId()).append(",\"step\":").append(e.step())
                    .append(",\"offset\":").append(e.offset()).append(",\"start\":").append(e.start())
                    .append(",\"length\":").append(e.length()).append(",\"parents\":").append(e.parents());
            quote(out.append(",\"type\":"),e.type());
            quote(out.append(",\"value\":"),e.value());
            out.append('}');
        }
        out.append(']');
    }
}
