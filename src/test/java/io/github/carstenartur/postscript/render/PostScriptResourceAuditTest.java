// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.render;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PostScriptResourceAuditTest {
    @Test void tracksCopiesAndSubstitutionsWithoutDisclosingText() throws Exception {
        String ps="""
                /Helvetica findfont 10 scalefont setfont 10 10 moveto (erased) show erasepage
                /Fixed findfont 10 scalefont setfont 10 10 moveto (secret) show copypage showpage
                """;
        String json=new PostScriptInput().inspect(
                new ByteArrayInputStream(ps.getBytes(StandardCharsets.US_ASCII)),72,72);
        assertTrue(json.contains("Fixed"));
        assertTrue(json.contains("Courier"));
        assertTrue(json.contains("\"substituted\":true,\"pages\":2"));
        assertTrue(json.contains("\"mapped\":12,\"missing\":0"));
        assertFalse(json.contains("secret"));
        assertFalse(json.contains("Helvetica"));
    }
}
