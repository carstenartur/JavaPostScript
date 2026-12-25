package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.eps.EpsReader;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Java2DFontMetrics;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.IIOImage;
import org.openjdk.jmh.annotations.*;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class PngDocumentBenchmark {
    @Param({"default","0.75","0.9"})
    public String quality;
    @Param({"1280x720","3840x2160"})
    public String fixture;
    private Interpreter interpreter;
    private Java2DRenderer renderer;
    private Path input,output;
    @Setup public void setup() throws Exception {
        interpreter=new Interpreter(150_000_000,new Java2DFontMetrics(),60_000_000,25_000_000,9_000_000);
        renderer=new Java2DRenderer(1,10_000_000);
        input=Path.of("target/png-documents",fixture+".eps");
        output=Files.createTempFile("png-document-",".png");
        var expected=render();
        convert();
        var actual=ImageIO.read(output.toFile());
        if(expected.getWidth()!=actual.getWidth()||expected.getHeight()!=actual.getHeight())
            throw new IllegalStateException("PNG dimensions differ");
        for(int y=0;y<expected.getHeight();y++)for(int x=0;x<expected.getWidth();x++)
            if(expected.getRGB(x,y)!=actual.getRGB(x,y))throw new IllegalStateException("PNG pixels differ");
        System.out.printf("PNG document fixture=%s quality=%s bytes=%d%n",fixture,quality,Files.size(output));
    }
    private java.awt.image.BufferedImage render() throws java.io.IOException {
        var doc=new EpsReader(interpreter,60_000_000).readStreaming(Files.readAllBytes(input));
        return renderer.render(doc.interpret(interpreter),doc.viewport());
    }
    @Benchmark public long convert() throws java.io.IOException {
        var image=render();
        if(quality.equals("default")){
            if(!ImageIO.write(image,"PNG",output.toFile()))throw new java.io.IOException("PNG writer unavailable");
        }else{
            var writer=ImageIO.getImageWritersByFormatName("png").next();
            try(var stream=new javax.imageio.stream.FileImageOutputStream(output.toFile())){
                writer.setOutput(stream);
                var param=writer.getDefaultWriteParam();
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(Float.parseFloat(quality));
                writer.write(null,new IIOImage(image,null,null),param);
            }finally{writer.dispose();}
        }
        return Files.size(output);
    }
    @TearDown public void cleanup() throws java.io.IOException {Files.deleteIfExists(output);}
}
