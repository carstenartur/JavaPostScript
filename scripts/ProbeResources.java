// SPDX-License-Identifier: MIT
import io.github.carstenartur.postscript.*;
import io.github.carstenartur.postscript.render.*;
import java.nio.charset.StandardCharsets;

/** Run the same inventory program as the reference interpreter with a private stdout. */
class ProbeResources {
    public static void main(String[] args) throws Exception {
        if(args.length!=0){
            var vm=new Interpreter(200_000,new PortableTrueType()).withLanguageLevel(LanguageLevel.LEVEL_3);
            var input=new java.io.BufferedReader(new java.io.InputStreamReader(System.in,StandardCharsets.UTF_8));
            for(String line;(line=input.readLine())!=null;){
                try {
                    System.out.println(vm.executeObjects(line).equals(java.util.List.of(true)));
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
