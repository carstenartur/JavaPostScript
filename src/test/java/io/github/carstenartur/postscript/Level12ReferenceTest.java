// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** PLRM third edition §§3.8, 3.11, 8.1–8.2 and Appendix A.2. See conformance/level12.md. */
class Level12ReferenceTest {
    private static Interpreter interpreter(LanguageLevel level) {
        return new Interpreter(200_000, new PortableTrueType(), 1_000_000, 200_000, 200_000,
                new PortableJpegDecoder()).withLanguageLevel(level);
    }

    @Test void lookupIncludesAliasesAndExcludesLaterBindings() throws IOException {
        var entries = Files.readAllLines(Path.of("conformance/level12-bindings.tsv"));
        for (var level : List.of(LanguageLevel.LEVEL_1, LanguageLevel.LEVEL_2)) {
            var vm = interpreter(level);
            // UserObjects is created lazily by the first definition.
            var source = new StringBuilder(level == LanguageLevel.LEVEL_2 ? "0 1 defineuserobject " : "");
            var names = new ArrayList<String>();
            var expected = new ArrayList<Boolean>();
            for (String line : entries.subList(1, entries.size())) {
                String[] fields = line.split("\\t");
                if ("-".equals(fields[1])) continue;
                names.add(fields[0]);
                expected.add(Integer.parseInt(fields[1]) <= level.number());
                // Strings keep brackets and dictionary delimiters literal in both scanners.
                source.append('(').append(fields[0]).append(") cvn where {pop true} {false} ifelse ");
            }
            assertEquals(342, names.size());
            check(vm, source.toString(), names, expected);
        }
    }

    @Test void explicitProfilesProvideTheErrorDictionary() throws IOException {
        var source = new StringBuilder();
        var names = new ArrayList<String>();
        for (String line : Files.readAllLines(Path.of("conformance/level12-bindings.tsv"))) {
            String[] fields = line.split("\\t");
            if (!"error".equals(fields[2])) continue;
            names.add(fields[0]);
            source.append("errordict /").append(fields[0]).append(" get xcheck ");
        }
        assertEquals(28, names.size());
        for (var level : List.of(LanguageLevel.LEVEL_1, LanguageLevel.LEVEL_2))
            check(interpreter(level), source.toString(), names, names.stream().map(n -> true).toList());
    }

    @Test void levelTwoFiltersIncludeEncodersWhenHostDecodersAreInstalled() {
        // PLRM Table 3.6 and A.3. Only the three Level 3 additions must be hidden.
        var filters = List.of("ASCIIHex", "ASCII85", "LZW", "RunLength", "CCITTFax", "DCT");
        var names = new ArrayList<String>();
        for (String filter : filters) {
            names.add(filter + "Encode");
            names.add(filter + "Decode");
        }
        names.addAll(List.of("NullEncode", "SubFileDecode", "FlateEncode", "FlateDecode", "ReusableStreamDecode"));
        var source = new StringBuilder();
        for (String name : names)
            source.append('/').append(name).append(" /Filter resourcestatus {pop pop true} {false} ifelse ");
        check(interpreter(LanguageLevel.LEVEL_2), source.toString(), names,
                names.stream().map(n -> !n.startsWith("Flate") && !n.equals("ReusableStreamDecode")).toList());
    }

    private static void check(Interpreter vm, String job, List<String> names, List<Boolean> expected) {
        for (var result : List.of(vm.executeObjects(job), vm.executeStreaming(job))) {
            assertEquals(names.size(), result.size());
            for (int i = 0; i < names.size(); i++)
                assertEquals(expected.get(i), result.get(i), vm.languageLevel() + " " + names.get(i));
        }
    }
}
