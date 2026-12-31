// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.render;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Export a verified reduced input. Existing paths are never overwritten. */
public final class ReduceCli {
    private static final String USAGE=
            "ReduceCli input.ps output.ps [--error NAME] [--operator OP] [--trials N]";

    private ReduceCli() {}

    public static void main(String[] args) throws IOException {
        if (args.length<2 || args.length%2!=0) throw new IllegalArgumentException(USAGE);
        String error=null,operator=null;
        int trials=96;
        for (int i=2;i<args.length;i+=2) {
            switch (args[i]) {
                case "--error" -> error=args[i+1];
                case "--operator" -> operator=args[i+1];
                case "--trials" -> trials=Integer.parseInt(args[i+1]);
                default -> throw new IllegalArgumentException(USAGE);
            }
        }
        Path input=Path.of(args[0]),output=Path.of(args[1]);
        byte[] source;
        try (var stream=Files.newInputStream(input)) {
            source=stream.readNBytes(FailureReducer.MAX_BYTES+1);
        }
        var result=FailureReducer.reduce(new String(source,StandardCharsets.ISO_8859_1),error,operator,trials);
        Files.writeString(output,result.source(),StandardCharsets.ISO_8859_1,StandardOpenOption.CREATE_NEW);
        System.err.println("Verified reproducer. "+source.length+" to "+result.source().length()+
                " bytes, "+result.trials()+" trials"+(result.budgetReached() ? " (budget reached)" : ""));
    }
}
