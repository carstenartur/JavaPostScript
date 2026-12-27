import io.github.carstenartur.postscript.browser.BrowserApi;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Isolate interpretation from raster delivery and comparison in JFR. */
class ProfileSelection {
    private static String binary(String file) throws IOException {
        return Files.readString(Path.of(file), StandardCharsets.ISO_8859_1);
    }

    public static void main(String[] args) throws IOException {
        String source = binary(args[0]);
        BrowserApi.setRasterFonts(binary(args[1]));
        BrowserApi.setRasterCmyk(21, binary(args[2]));
        int pages = Integer.parseInt(args[3]);
        for(int run=0; run<Integer.parseInt(args[4]); run++){
            BrowserApi.openRasterJob(source,120_000_000,4967,7017,600);
            long start = System.nanoTime();
            for(int page=1; page<=pages; page++){
                int status = BrowserApi.selectRasterPage(page);
                if(status!=(page==1 ? 0 : 1))throw new IOException("Unexpected restart");
            }
            if(!BrowserApi.finishRasterJob())throw new IOException("Extra output");
            System.out.println("Selection ms " + (System.nanoTime()-start)/1e6);
        }
    }
}
