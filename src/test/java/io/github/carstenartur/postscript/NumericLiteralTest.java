package io.github.carstenartur.postscript;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic programs derived from PLRM, 3rd ed., §3.2.2 (numbers) and §8.2 (token, cvi, cvr, cvrs, syntaxerror). */
class NumericLiteralTest {
    private final Interpreter vm = new Interpreter(100_000);

    private void check(String program, List<?> expected) {
        assertEquals(expected, vm.executeObjects(program), program);
        assertEquals(expected, vm.executeStreaming(program), program);
        var bytes = program.getBytes(StandardCharsets.US_ASCII);
        assertEquals(expected, vm.executeStreaming(new ByteArrayInputStream(bytes)), program);
    }

    @Test void interpretsEveryRadixAsA32BitPattern() {
        for (int base = 2; base <= 36; base++) {
            String prefix = base + "#";
            String max = Integer.toString(Integer.MAX_VALUE, base);
            String sign = Long.toString(1L << 31, base);
            String all = Long.toString(0xffff_ffffL, base).toUpperCase(Locale.ROOT);
            check(prefix + max + " " + prefix + sign + " " + prefix + all + " dup type /integertype eq",
                    List.of(2147483647d, -2147483648d, -1d, true));
        }
    }

    @Test void preservesSignedValuesThroughTokenAndConversionOperators() {
        check("(16#FFfFffEe rest) token pop (10#4294967295) cvi (16#80000000) cvr dup type /realtype eq",
                List.of("rest", -18d, -1d, -2147483648d, true));
        check("16#ffffffff 16 8 string cvrs 16#80000000 2 32 string cvrs",
                List.of("FFFFFFFF", "1" + "0".repeat(31)));
        check("/p {16#ffffffff 7 and} def p 16#80000000 0 lt", List.of(7d, true));
    }

    @Test void decimalOverflowPromotesButRadixIsAlwaysAnInteger() {
        check("2147483648 type /realtype eq 4294967295 type /realtype eq 10#4294967295 type /integertype eq "
                + "16#EEEEEEEE type /integertype eq 1e-999 type /realtype eq", List.of(true, true, true, true, true));
    }

    @Test void rejectsOnlyCompleteOutOfRangeNumbers() {
        for (int base = 2; base <= 36; base++) {
            String literal = base + "#" + Long.toString(1L << 32, base);
            assertEquals("limitcheck", assertThrows(IllegalArgumentException.class, () -> vm.compile(literal)).getMessage(), literal);
            assertEquals("limitcheck", assertThrows(IllegalArgumentException.class, () -> vm.executeStreaming(literal)).getMessage(), literal);
        }
        check("/16#100000000G 9 def 16#100000000G 16#" + "0".repeat(8200) + "f", List.of(9d, 15d));
        for (String name : List.of("16#" + "F".repeat(1000) + "Z", "-16#ff", "16#-ff", "2#2", "1e999x"))
            assertEquals(Lexer.Kind.NAME, Lexer.scan(name, 1).getFirst().kind());
    }

    @Test void overflowIsARecoverableLanguageErrorWhenScanningStrings() {
        for (String literal : List.of("16#100000000", "36#" + "Z".repeat(100), "1e999", "-9.0e999", "9".repeat(400))) {
            for (String operator : List.of("cvi", "cvr", "token")) {
                check("(" + literal + ") {" + operator + "} stopped $error /errorname get /limitcheck eq",
                        List.of(literal, true, true));
            }
        }
    }

    @Test void aStorageBudgetIsStillAHardLimit() {
        String source = "<< /MaxLocalVM 1024 >> setuserparams {4096 string} stopped";
        var error = assertThrows(IllegalArgumentException.class, () -> vm.executeObjects(source));
        assertTrue(error.getMessage().startsWith("limitcheck: logical VM budget"));
    }

    @Test void malformedTokensRaiseSyntaxerrorAndPreserveTheInput() {
        for (String literal : List.of("{", "}", "(", "(abc\\", ")", ">", "<a", "<abZ>", "<~z", "<~!~>", "<~uuuuu~>", "<~!z~>", "<~!!!!~")) {
            String hex = HexFormat.of().formatHex(literal.getBytes(StandardCharsets.US_ASCII));
            check("<" + hex + "> {token} stopped $error /errorname get /syntaxerror eq", List.of(literal, true, true));
        }
        check("(<~z~> 9) token pop length (<A> 1) token pop 0 get", List.of("9", 4d, "1", 160d));
    }

    @Test void filterDataErrorsStayDistinctFromLiteralSyntax() {
        check("(!~>) /ASCII85Decode filter {read} stopped exch pop $error /errorname get /ioerror eq",
                List.of(true, true));
        check("(1e+) token pop type /nametype eq exch pop", List.of(true));
    }
}
