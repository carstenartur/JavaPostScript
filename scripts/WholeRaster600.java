import io.github.carstenartur.postscript.browser.BrowserApi;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Compare one complete job with concatenated RGB24 references on stdin, using the JVM. */
class WholeRaster600 {
    private static String binary(String path) throws IOException {
        return Files.readString(Path.of(path), StandardCharsets.ISO_8859_1);
    }

    public static void main(String[] args) throws IOException {
        var index = Integer.parseInt(args[0]);
        var pages = Integer.parseInt(args[1]);
        var row = Files.readAllLines(Path.of("72.tsv")).get(index).split("\\s+");
        int x = Integer.parseInt(row[1]), y = Integer.parseInt(row[2]);
        int w = (Integer.parseInt(row[3])*25+2)/3, h = (Integer.parseInt(row[4])*25+2)/3;
        var prefix = x==0 && y==0 ? "" : -x+" "+(-y)+" translate\n";
        BrowserApi.setRasterFonts(binary(args[2]));
        BrowserApi.setRasterCmyk(21,binary(args[3]));
        if(Boolean.getBoolean("benchmark.trusted"))
            BrowserApi.openTrustedRasterJob(prefix+binary(row[0]),600_000_000,w,h,600);
        else BrowserApi.openRasterJob(prefix+binary(row[0]),120_000_000,w,h,600);
        var reference = new byte[3*w*192];
        boolean passed = true;
        for(int page=1; page<=pages; page++){
            long start = System.nanoTime();
            int state = BrowserApi.selectRasterPage(page);
            long open = System.nanoTime()-start, bands = 0, error = 0, ink = 0, mass = 0;
            for(int top=0; top<h; top+=192){
                int n = Math.min(192,h-top);
                start = System.nanoTime();
                String rgba = BrowserApi.readRasterBand(w,h,top,n);
                bands += System.nanoTime()-start;
                if(rgba.length()!=4*w*n || System.in.readNBytes(reference,0,3*w*n)!=3*w*n)
                    throw new IOException("Short band");
                for(int i=0,j=0; i<rgba.length(); i++){
                    if((i&3)==3)continue;
                    int actual=rgba.charAt(i), expected=reference[j++]&255;
                    error+=Math.abs(actual-expected);
                    ink+=255-expected;
                    mass+=255-actual;
                }
            }
            double mae=error/(3.0*255*w*h);
            boolean ok=ink>0 && mass>0 && mae<=.02 && error<=ink*.2;
            passed &= ok;
            System.out.printf(Locale.ROOT,
                """
                {"index":%d,"page":%d,"navigation":"%s","openMs":%f,"bandMs":%f,"ms":%f,"mae":%s,"inkError":%s,"mass":%d,"pass":%b}
                """, index,page,state==1?"resume":"start",open/1e6,bands/1e6,(open+bands)/1e6,
                mae,ink==0?"null":Double.toString((double)error/ink),mass,ok);
        }
        if(!BrowserApi.finishRasterJob() || System.in.read()!=-1)throw new IOException("Page count mismatch");
        if(!passed)throw new IOException("Failed comparison");
    }
}
