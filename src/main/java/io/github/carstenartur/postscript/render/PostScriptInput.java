package io.github.carstenartur.postscript.render;

import io.github.carstenartur.document.DocumentJob;
import io.github.carstenartur.document.analysis.PrintInput;
import io.github.carstenartur.document.analysis.PrintJob;
import io.github.carstenartur.document.analysis.ResourceAudit;
import io.github.carstenartur.document.analysis.ResourceInspector;
import io.github.carstenartur.document.spi.Descriptor;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.VirtualFileSystem;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Set;

/** Desktop-only provider for explicit local PS input. Each invocation has an independent VM. */
public final class PostScriptInput implements PrintInput {
    @Override public String format() { return "ps"; }

    @Override public Descriptor descriptor() {
        return new Descriptor("postscript", format(), Descriptor.API_VERSION, Set.of("default"),
                Set.of(Descriptor.Effect.EXECUTE_CODE));
    }

    private static Interpreter interpreter() throws IOException {
        int budget=Integer.getInteger("postscript.maxSteps",120_000_000);
        if (budget<1 || budget>600_000_000) throw new IllegalArgumentException("Invalid instruction budget");
        return new Interpreter(budget,new Java2DFontMetrics(true),10_000_000,25_000_000,8_000_000,
                new Java2DDctDecoder(),Java2DCmykColorTransform.configured(),
                new VirtualFileSystem(Map.of(),Set.of("%stdout"),1_048_576),new Java2DClipPathResolver());
    }

    @Override public DocumentJob.Source source(InputStream input,double width,double height) throws IOException {
        return PostScriptSource.analysis(interpreter(),input,width,height,true,page->{});
    }

    @Override public String inspect(InputStream input,double width,double height) throws IOException {
        var fonts=new PostScriptSource.TextCapture() {
            private ResourceAudit current=new ResourceAudit();
            @Override public void runStart(int drawing) {}
            @Override public void accept(PostScriptPage page) {}
            @Override public void font(String name,boolean substitute,int mapped,int missing) {
                current.font(name,substitute,mapped,missing);
            }
            @Override public void erased() { current=new ResourceAudit(); }
        };
        var job=PostScriptSource.analysis(interpreter(),input,width,height,true,fonts);
        return ResourceInspector.inspect(job,()->fonts.current);
    }

    @Override public PrintJob analyze(InputStream input,double width,double height,int dpi,boolean plates)
            throws IOException {
        return PostScriptAnalysis.analyze(interpreter(),input,width,height,dpi,plates);
    }
}
