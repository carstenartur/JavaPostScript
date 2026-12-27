package io.github.carstenartur.postscript;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

class CidDataTest {
    private static String bytes(String hex) {
        return new String(HexFormat.of().parseHex(hex), StandardCharsets.ISO_8859_1);
    }

    @Test void hexUsesDecodedLengthAndLeavesFollowingToken() {
        var input = new Lexer.Cursor("0\0A b\tf\r\nC\f>7", 100);
        var data = new PsString(3);
        CidData.read(input, data, "Hex", () -> {});
        assertEquals(10, data.get(0));
        assertEquals(191, data.get(1));
        assertEquals(192, data.get(2));
        assertEquals('7', input.readByte());
    }

    @Test void binaryRetainsWhitespaceAndDelimiterBytes() {
        var input = new Lexer.Cursor(" \0>ÿ!", 100);
        var data = new PsString(4);
        CidData.read(input, data, "Binary", () -> {});
        assertEquals(32, data.get(0));
        assertEquals(0, data.get(1));
        assertEquals(62, data.get(2));
        assertEquals(255, data.get(3));
        assertEquals('!', input.readByte());
    }

    @Test void rejectsBadHexAndIncorrectLengths() {
        for (String input : List.of("a0", ">", "GG>", "a00>", "a\u0001b>", "ff 00>")) {
            var ex = assertThrows(IllegalArgumentException.class, () ->
                CidData.read(new Lexer.Cursor(input, 100), new PsString(1), "Hex", () -> {}));
            assertTrue(ex.getMessage().startsWith("ioerror"));
        }
        assertThrows(IllegalArgumentException.class, () ->
            CidData.read(new Lexer.Cursor("", 100), new PsString(1), "Binary", () -> {}));
    }

    @Test void mapUsesAbsoluteUnsignedOffsetsAndTerminalEntry() {
        String data = bytes("ffff000100000102000105") + ".".repeat(245) + "abxyz";
        assertEquals(List.of("ab", "xyz"), CidData.subroutines(data, 2, 3, 2, () -> {}));
        assertEquals(List.of("", "x"), CidData.subroutines(bytes("03030478"), 0, 1, 2, () -> {}));
        for (String hex : List.of("0001", "00040003", "00040005"))
            assertThrows(IllegalArgumentException.class, () ->
                CidData.subroutines(bytes(hex), 0, 2, 1, () -> {}));
        assertThrows(IllegalArgumentException.class, () ->
            CidData.subroutines(bytes("00000008ffffffff"), 0, 4, 1, () -> {}));
    }

    @Test void registersFontAndRestoresScopeOnlyForCidInit() {
        var vm = new Interpreter(10000);
        String program = " 5 dict begin /CIDFontName /Test def /CIDFontType 0 def (Hex) 1 StartData A>";
        assertEquals(List.of(160d, 3d), vm.executeStreaming("/CIDInit /ProcSet findresource begin" + program
                + " /Test /CIDFont findresource /GlyphData get 0 get countdictstack"));
        assertThrows(IllegalArgumentException.class, () -> vm.executeStreaming("5 dict begin" + program));
    }
}
