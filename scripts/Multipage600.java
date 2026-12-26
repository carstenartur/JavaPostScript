import io.github.carstenartur.document.pdf.RasterExport;
import io.github.carstenartur.postscript.Interpreter;
import io.github.carstenartur.postscript.PortableJpegDecoder;
import io.github.carstenartur.postscript.PortablePathResolver;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import io.github.carstenartur.postscript.render.PostScriptPage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.Set;

/** Stream one Letter job while exporting selected one-based pages. */
class Multipage600 {
    public static void main(String[] args)throws Exception{
        var wanted=Set.of(args[2].split(","));
        var out=Path.of(args[1]);
        var device=new Interpreter.RasterDevice(0,0,600.0/72,5100,6600);
        var vm=new Interpreter(Integer.getInteger("benchmark.operations",120000000),new Java2DFontMetrics(true),10000000,25000000,8000000,
                new PortableJpegDecoder(),null,null,new PortablePathResolver(),Interpreter.MaskSampling.HONOR_HINT,device);
        int[] count={0,0};
        try(var stream=Files.newInputStream(Path.of(args[0]))){
            vm.renderPagesStreaming(stream,page->{
                String number=Integer.toString(++count[0]);
                if(!wanted.contains(number))return;
                var start=System.nanoTime();
                try(var sink=Files.newOutputStream(out.resolve(number+".png"),StandardOpenOption.CREATE_NEW)){
                    new RasterExport(5100,6600,128).png(new PostScriptPage(page,612,792),sink);
                }catch(IOException failure){
                    throw new UncheckedIOException(failure);
                }
                count[1]++;
                System.out.println(number+" PNG ms "+(System.nanoTime()-start)/1e6);
            });
        }finally{
            System.out.println("Pages emitted "+count[0]+", exported "+count[1]);
        }
        if(count[1]!=wanted.size())throw new IOException("Missing selected pages");
    }
}
