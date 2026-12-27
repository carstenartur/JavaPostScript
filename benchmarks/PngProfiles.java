import java.nio.file.Files;
import java.nio.file.Path;

/** Compare FAST and SPARSE on preflighted inputs. */
public final class PngProfiles {
    public static void main(String[] args)throws Exception{
        var lines=Files.readAllLines(Path.of(args[0]));
        int order=Integer.parseInt(args[3]);
        var png=Files.createTempFile("profiles",".png");
        try{
            var probe=new FormatProbe(Path.of(args[1]),Integer.parseInt(args[2]),png);
            for(int i=-Math.min(60,lines.size());i<lines.size();i++){
                var result=probe.profiles(lines.get(i<0?-1-i:i),((i+order)&1)!=0);
                if(i>=0)System.out.println(result);
            }
        }finally{Files.deleteIfExists(png);}
    }
}
