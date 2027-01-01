// SPDX-License-Identifier: MIT
import io.github.carstenartur.postscript.*;
import io.github.carstenartur.postscript.render.*;
import java.nio.charset.StandardCharsets;

/** Run the same inventory program as the reference interpreter with a private stdout. */
class ProbeResources {
    public static void main(String[] args) throws Exception {
        if(args.length!=0){
            var input=new java.io.BufferedReader(new java.io.InputStreamReader(System.in,StandardCharsets.UTF_8));
            for(String line;(line=input.readLine())!=null;){
                String[] fields=line.split("\t",3);
                System.err.println("case\t"+fields[0]);
                var files=switch(fields[1]){
                    case "files" -> VirtualFileSystem.scratch(1_000_000);
                    case "console" -> new VirtualFileSystem(java.util.Map.of("%stdin",
                            "41 1 add 42 eq\n".getBytes(StandardCharsets.US_ASCII)),java.util.Set.of("%stdout"),10000);
                    default -> null;
                };
                var level=fields[1].equals("compatibility")?LanguageLevel.COMPATIBILITY:LanguageLevel.LEVEL_3;
                var vm=new Interpreter(200_000,new PortableTrueType(),1_000_000,200_000,200_000,
                        new PortableJpegDecoder(),null,files).withLanguageLevel(level);
                try {
                    System.out.println(vm.executeStreaming(fields[2]).equals(java.util.List.of(true)));
                } catch(IllegalArgumentException ex){
                    System.out.println("error");
                }
            }
            return;
        }
        var files=VirtualFileSystem.scratch(2_000_000);
        var vm=new Interpreter(2_000_000,new Java2DFontMetrics(),1_000_000,100000,100000,
                new Java2DDctDecoder(),null,files);
        vm.render(new String(System.in.readAllBytes(),StandardCharsets.UTF_8));
        System.out.write(files.output("%stdout"));
    }
}
