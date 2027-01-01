package io.github.carstenartur.postscript.render;

import io.github.carstenartur.document.DocumentJob;
import io.github.carstenartur.postscript.GraphicsModel;
import io.github.carstenartur.postscript.Interpreter;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.function.Consumer;

// PLRM §6.2 describes the page device. Caller-supplied media override auto-detection.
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

    /** Optional viewer hooks. The first drawing index for each mapped run is
     * delivered in paint order immediately before accepting each output page. */
    public interface TextCapture extends Consumer<PostScriptPage> {
        void runStart(int drawing);
        default void font(String name,boolean substitute,int mapped,int missing) {}
        default void erased() {}
        default void paintOrigin(int drawing,int offset) {}
    }

    /** Analysis is opt-in. Media can be taken from setpagedevice on the JVM or fixed for preview. */
    public static DocumentJob.Source analysis(Interpreter vm, InputStream input, double width, double height,
                                              boolean useMedia, Consumer<PostScriptPage> capture) {
        if (!(width>0 && height>0 && Double.isFinite(width+height)))
            throw new IllegalArgumentException("Invalid media size");
        return receiver -> {
            try {
                vm.renderPagesStreaming(input,new Interpreter.AnalysisSink() {
                    private final java.util.Set<Hint> hints = new java.util.LinkedHashSet<>();
                    private double minSize=Double.POSITIVE_INFINITY;
                    private boolean substitution;
                    @Override public void resource(String type,String label) {
                        if (type.equals("font-size-pt")) {
                            minSize=Math.min(minSize,Double.parseDouble(label));
                            return;
                        }
                        if (type.equals("substitution")) substitution=true;
                        if (hints.size()<256) hints.add(new Hint(type,label.substring(0,Math.min(label.length(),192))));
                    }
                    @Override public boolean locateText() { return capture instanceof TextCapture; }
                    @Override public void runStart(int drawing) {
                        if (capture instanceof TextCapture target) target.runStart(drawing);
                    }
                    @Override public void paintOrigin(int drawing,int offset) {
                        if (capture instanceof TextCapture target) target.paintOrigin(drawing,offset);
                    }
                    @Override public void font(String name,boolean substitute,int mapped,int missing) {
                        if (capture instanceof TextCapture target) target.font(name,substitute,mapped,missing);
                    }
                    @Override public void erased() {
                        hints.clear();
                        minSize=Double.POSITIVE_INFINITY;
                        substitution=false;
                        if (capture instanceof TextCapture target) target.erased();
                    }
                    @Override public void page(GraphicsModel.Page model,java.util.List<String> runs) {
                        var size=useMedia ? model.pageSize() : null;
                        var page=new PostScriptPage(model,size==null ? width : size.width(),
                                size==null ? height : size.height(),
                                io.github.carstenartur.document.structure.Structure.mapped(runs));
                        capture.accept(page);
                        try {
                            receiver.accept(new Annotated(page,java.util.List.copyOf(hints),minSize,substitution));
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    }
                });
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
        };
    }

    private record Hint(String type,String value) {}
    private record Annotated(PostScriptPage page,java.util.List<Hint> hints,double minSize,boolean substitution)
            implements io.github.carstenartur.document.Page {
        public double width() { return page.width(); }
        public double height() { return page.height(); }
        public io.github.carstenartur.document.structure.Structure structure() { return page.structure(); }
        public void replay(Canvas canvas) throws IOException {
            if (canvas.inventory()) {
                for (Hint hint:hints) canvas.resource(hint.type(),hint.value());
                if (Double.isFinite(minSize)) canvas.resource("font-size-pt",Double.toString(minSize));
                if (substitution) canvas.resource("has-substitution","true");
            }
            page.replay(canvas);
        }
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
