// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.render;

import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class FailureReducerTest {
    @Test void removesLinesAndTokensPreservingTheRequestedFailure() {
        String ps="%!PS\r\n/unused 42 def\r\n(ignored) pop 1 0 div 7 pop\r\nshowpage";
        var result=FailureReducer.reduce(ps,"undefinedresult","div",96);
        assertEquals("1 0 div",result.source().trim());
        assertFalse(result.budgetReached());
        assertThrows(IllegalArgumentException.class,()->FailureReducer.reduce(ps,"typecheck","div",32));
        assertThrows(IllegalArgumentException.class,()->FailureReducer.reduce(ps,"undefinedresult","add",32));
    }

    @Test void preservesProcedureContextAndStopsAtTheBudget() {
        String ps="/bad { 1 0 div } def\n1 2 add pop\nbad\n1 0 div";
        var result=FailureReducer.reduce(ps,"undefinedresult","div",64);
        assertTrue(result.source().contains("/bad"));
        assertTrue(result.source().trim().endsWith("bad"));
        var shortRun=FailureReducer.reduce(ps,null,null,1);
        assertEquals(1,shortRun.trials());
        assertTrue(shortRun.budgetReached());
        assertThrows(IllegalArgumentException.class,()->FailureReducer.reduce(ps,null,null,513));
    }

    @Test void cliPreservesBytesAndNeverOverwritesInputs(@TempDir Path directory) throws Exception {
        Path input=directory.resolve("input.ps"),output=directory.resolve("out.ps");
        String ps="2 2 add pop\n(\u00ff) 1 add";
        Files.writeString(input,ps,StandardCharsets.ISO_8859_1);
        String[] args={input.toString(),output.toString(),"--error","typecheck","--operator","add"};
        ReduceCli.main(args);
        assertEquals("(\u00ff) 1 add",Files.readString(output,StandardCharsets.ISO_8859_1).trim());
        assertThrows(FileAlreadyExistsException.class,()->ReduceCli.main(args));
        assertEquals(ps,Files.readString(input,StandardCharsets.ISO_8859_1));
        Files.writeString(input,"showpage");
        Files.delete(output);
        assertThrows(IllegalArgumentException.class,()->ReduceCli.main(args));
        assertFalse(Files.exists(output));
    }
}
