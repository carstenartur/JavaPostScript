import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.eps.EpsReader;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import java.lang.ref.Reference;
import java.nio.file.Files;
import java.nio.file.Path;

class RetainedPage {
    static Object load(String path) throws Exception {
        var interpreter=new Interpreter(1_000_000,new Java2DFontMetrics());
        return new EpsReader(interpreter,1_000_000)
            .readStreaming(Files.readAllBytes(Path.of(path))).interpret(interpreter);
    }
    public static void main(String[] args) throws Exception {
        Object page=load(args[0]);
        var jcmd=Path.of(System.getProperty("java.home"),"bin","jcmd");
        var process=new ProcessBuilder(jcmd.toString(),Long.toString(ProcessHandle.current().pid()),
            "GC.class_histogram").inheritIO().start();
        int status=process.waitFor();
        Reference.reachabilityFence(page);
        if(status==0){
            page=null;
            var baseline=new ProcessBuilder(jcmd.toString(),Long.toString(ProcessHandle.current().pid()),"GC.class_histogram").inheritIO().start();
            if(baseline.waitFor()!=0)throw new IllegalStateException("Baseline histogram failed");
        }
        if(status!=0)throw new IllegalStateException("Histogram failed: "+status);
    }
}
