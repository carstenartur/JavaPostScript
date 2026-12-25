package io.github.carstenartur.postscript.render;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.IIOImage;

/** Lossless PNG output with explicit compression policy. */
public final class PngOutput {
    public enum Profile { DEFAULT, COMPACT, BALANCED, FAST, UNCOMPRESSED }
    private PngOutput(){}
    public static void write(BufferedImage image,Path path,Profile profile) throws IOException {
        java.util.Objects.requireNonNull(profile);
        if(profile==Profile.DEFAULT){
            if(!ImageIO.write(image,"PNG",path.toFile()))throw new IOException("PNG writer unavailable");
            return;
        }
        var writers=ImageIO.getImageWritersByFormatName("png");
        if(!writers.hasNext())throw new IOException("PNG writer unavailable");
        var writer=writers.next();
        try(var file=java.nio.file.Files.newOutputStream(path);
            var output=ImageIO.createImageOutputStream(file)){
            if(output==null)throw new IOException("PNG output unavailable");
            writer.setOutput(output);
            var param=writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(switch(profile){
                case COMPACT -> 0f;
                case BALANCED -> 0.75f;
                case FAST -> 0.9f;
                case UNCOMPRESSED -> 1f;
                case DEFAULT -> throw new AssertionError();
            });
            writer.write(null,new IIOImage(image,null,null),param);
        }finally{writer.dispose();}
    }
}
