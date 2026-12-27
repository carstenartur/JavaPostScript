import io.github.carstenartur.postscript.browser.BrowserApi;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;

/** Produce genuine JVM SVG files from the same first-page device as the browser. */
class CorpusSvg {
    public static void main(String[] args) throws Exception {
        BrowserApi.setRasterFonts(Files.readString(Path.of("faces.bin"),StandardCharsets.ISO_8859_1));
        BrowserApi.setRasterCmyk(21,Files.readString(Path.of("cmyk21.bin"),StandardCharsets.ISO_8859_1));
        var rows=Files.readAllLines(Path.of("72.tsv"));
        var out=Files.createDirectories(Path.of("jvm-svg"));
        for(int i=0;i<rows.size();i++){
            String[] fields=rows.get(i).split("\\s+");
            int x=Integer.parseInt(fields[1]),y=Integer.parseInt(fields[2]);
            int w=(Integer.parseInt(fields[3])*25+2)/3,h=(Integer.parseInt(fields[4])*25+2)/3;
            var input=Path.of(fields[0]);
            var target=out.resolve(i+".gz");
            Files.deleteIfExists(target);
            if(!java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(input))).equals(input.getFileName().toString()))
                throw new IllegalArgumentException("Invalid input "+i);
            try {
                var prefix=x==0&&y==0?"":-x+" "+(-y)+" translate\n";
                String source=prefix+Files.readString(input,StandardCharsets.ISO_8859_1);
                long start=System.nanoTime();
                BrowserApi.openFirstRaster(source,120_000_000,w,h,600);
                String svg=BrowserApi.selectedSvg();
                long ms=(System.nanoTime()-start)/1_000_000;
                var tmp=out.resolve(i+".tmp");
                try(var gz=new GZIPOutputStream(Files.newOutputStream(tmp))){
                    gz.write(svg.getBytes(StandardCharsets.UTF_8));
                }
                Files.move(tmp,target);
                System.out.println(i+" OK "+svg.length()+" "+ms);
            } catch(Exception failure){
                System.out.println(i+" ERROR "+failure);
            } finally { BrowserApi.clearRasterPage(); }
        }
    }
}
