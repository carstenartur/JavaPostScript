import io.github.carstenartur.postscript.Interpreter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/** Compare system dictionary types and isolated empty-stack calls. No coverage claims. */
public final class OperatorProbe {
    private OperatorProbe(){}
    public static void main(String[] args) throws Exception {
        var excluded=Set.of("start","executive","quit","exit","stop","prompt","stack","pstack","flush","flushfile","currentfile","showpage","copypage","save","gsave","grestore","grestoreall","cleardictstack","end","begin","closefile","file","run","deletefile","renamefile","startjob","setpagedevice","erasepage","initgraphics","initmatrix","initclip","setglobal","vmreclaim","endcmap","begincmap");
        System.out.println("name\tjavaType\tgsType\tjavaEmpty\tgsEmpty");
        var linesOfManifest=Files.readAllLines(Path.of("docs/conformance.tsv"));
        for(var line:linesOfManifest.subList(1,linesOfManifest.size())){
            String name=line.split("\\t")[0];
            if(!name.matches("[a-zA-Z0-9=<>\\[\\]]+"))throw new IllegalArgumentException(name);
            var ps=new Interpreter(10000);
            String key="("+name+") cvn ";
            String type="systemdict "+key+"known { systemdict "+key+"get type 64 string cvs } { (absent) } ifelse";
            String actual=ps.executeObjects(type).getFirst().toString();
            String command=key+"load exec";
            boolean enabled=!excluded.contains(name);
            String probe=type+" = "+(enabled?"{ "+command+" } stopped { $error /errorname get = } { (ok) = } ifelse":"(skip) =");
            var child=new ProcessBuilder("gs","-q","-dSAFER","-dBATCH","-dNOPAUSE","-dNODISPLAY","-c",probe).redirectErrorStream(true).start();
            if(!child.waitFor(5,java.util.concurrent.TimeUnit.SECONDS)){child.destroyForcibly();throw new IllegalStateException(name);}
            var lines=child.inputReader().lines().toList();
            String status="skip";
            if(enabled)try{ps.executeObjects(command);status="ok";}catch(IllegalArgumentException ex){status=ex.getMessage().split("[: ]")[0];}
            System.out.println(String.join("\t",name,actual,lines.getFirst(),status,child.exitValue()==0?lines.getLast():"probe-failed"));
        }
    }
}
