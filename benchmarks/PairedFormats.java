import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

/** Run only with trusted JARs and preflighted inputs. Loaders isolate versions, not permissions. */
public final class PairedFormats {
    private static URLClassLoader loader(String file)throws Exception{
        URL classes=PairedFormats.class.getProtectionDomain().getCodeSource().getLocation();
        return new URLClassLoader(new URL[]{Path.of(file).toUri().toURL(),classes},ClassLoader.getPlatformClassLoader());
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=6&&!(args.length==7&&args[6].equals("--interpreter")))
            throw new IllegalArgumentException("base.jar candidate.jar inputs.tsv cmyk21.bin dpi order(0|1) [--interpreter]");
        var lines=Files.readAllLines(Path.of(args[2]));
        int order=Integer.parseInt(args[5]);
        var png=Files.createTempFile("format",".png");
        try(var base=loader(args[0]);var candidate=loader(args[1])){
            Object[] probes=new Object[2];
            for(int j=0;j<2;j++){
                var type=(j==0?base:candidate).loadClass(args.length==7?"InterpretProbe":"FormatProbe");
                probes[j]=type.getConstructor(Path.class,int.class,Path.class)
                        .newInstance(Path.of(args[3]),Integer.parseInt(args[4]),png);
            }
            for(int i=-Math.min(60,lines.size());i<lines.size();i++){
                String line=lines.get(i<0?-1-i:i);
                for(int j=0;j<2;j++){
                    int version=(i+j+order)&1;
                    Object probe=probes[version];
                    var result=probe.getClass().getMethod("measure",String.class).invoke(probe,line);
                    if(i>=0)System.out.println(version+" "+result);
                }
            }
        }finally{Files.deleteIfExists(png);}
    }
}
