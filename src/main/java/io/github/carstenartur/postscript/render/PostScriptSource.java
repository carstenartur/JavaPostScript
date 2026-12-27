package io.github.carstenartur.postscript.render;

import io.github.carstenartur.document.DocumentJob;
import io.github.carstenartur.postscript.GraphicsModel;
import io.github.carstenartur.postscript.Interpreter;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.function.Consumer;

/** Adapts the native streaming callback. Input ownership stays with the caller. */
public final class PostScriptSource {
    private PostScriptSource() {}

    public static DocumentJob.Source stream(Interpreter vm, InputStream input, double width, double height) {
        Objects.requireNonNull(vm);
        Objects.requireNonNull(input);
        return source(sink -> vm.renderPagesStreaming(input,sink),width,height);
    }

    public static DocumentJob.Source program(Interpreter vm, String input, double width, double height) {
        Objects.requireNonNull(vm);
        Objects.requireNonNull(input);
        return source(sink -> vm.renderPagesStreaming(input,sink),width,height);
    }

    private static DocumentJob.Source source(Consumer<Consumer<GraphicsModel.Page>> run,
                                              double width, double height) {
        if (!(width > 0 && height > 0 && Double.isFinite(width) && Double.isFinite(height)))
            throw new IllegalArgumentException("Invalid media size");
        return receiver -> {
            try {
                run.accept((Interpreter.StructuredSink)(page,runs) -> {
                    try {
                        receiver.accept(new PostScriptPage(page,width,height,io.github.carstenartur.document.structure.Structure.mapped(runs)));
                    } catch (IOException failure) {
                        throw new UncheckedIOException(failure);
                    }
                });
            } catch (UncheckedIOException failure) {
                throw failure.getCause();
            }
        };
    }
}
