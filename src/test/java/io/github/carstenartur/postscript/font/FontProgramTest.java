// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.font;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FontProgramTest {
    @Test void dynamicTableAndCallback() throws IOException {
        var table = FontProgram.metrics2("/Metrics2 2 dict dup begin 2 1 3 { [ 1 index 50 mul -900 300 800 ] def } for end def", 4);
        assertTrue(table.computed());
        assertEquals(2, table.entries().size());
        assertEquals(150, table.entries().get(3).wx());
        assertThrows(UnsupportedOperationException.class, () -> table.entries().clear());
        var callback = FontProgram.cDevProc("/CDevProc {pop 2 mul} bind def");
        assertEquals(1600, callback.metrics(600,0,0,0,200,700,25,-900,300,800,2)[9]);
        var others = FontProgram.otherSubrs("/OtherSubrs [{} {} {} {} {2 div}] def");
        assertArrayEquals(new double[]{2.5}, others.get(4).evaluate(new double[]{5}));
        assertArrayEquals(new double[]{0, -2, 1.25}, FontProgram.cDevProc("/CDevProc {}").evaluate(new double[]{-0.0, -2, 1.25}));
    }

    @Test void isolationAndLimits() throws IOException {
        for (String code : List.of("file", "false { run } if", "currentdict", "save", "loop", "quit", "exec",
                "systemdict", "0 0 div", "1e999", "50000 {1 pop} repeat", "{".repeat(10), "1 ".repeat(514))) {
            assertThrows(IOException.class, () -> FontProgram.cDevProc("/CDevProc {" + code + "}").evaluate(new double[0]), code);
        }
        for (String body : List.of("1 [1 2 3 4] def 1 [1 2 3 4] def", "0 1 3 { [1 2 3 4] def } for",
                "0.5 [1 2 3 4] def", "1 [1 2] def", "0 0 1 {pop} for", "1 [2 3 4 file] def", "1 [0 0 1 1]")) {
            assertThrows(IOException.class, () -> FontProgram.metrics2("/Metrics2 3 dict dup begin " + body + " end def", 3), body);
        }
        assertFalse(FontProgram.metrics2("/Metrics2 1 dict dup 1 [1 2 3 4] put def", 3).computed());
        assertEquals(1, FontProgram.metrics2("/Metrics2 <<1[1 2 3 4]>> def", 2).entries().size());
    }
}
