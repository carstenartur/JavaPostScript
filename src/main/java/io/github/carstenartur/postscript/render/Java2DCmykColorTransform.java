package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.CmykColorTransform;
import io.github.carstenartur.postscript.GraphicsModel;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

// PLRM §7.2 describes conversions between device spaces. ICC selection is host policy.
/** ICC input profile explicitly selected by the host; PostScript cannot load profiles from disk. */
public final class Java2DCmykColorTransform implements CmykColorTransform {
    private final ICC_ColorSpace source;
    public Java2DCmykColorTransform(ICC_Profile profile){
        Objects.requireNonNull(profile);
        if(profile.getColorSpaceType()!=ColorSpace.TYPE_CMYK)throw new IllegalArgumentException("CMYK profile required");
        source=new ICC_ColorSpace(profile);
    }
    @Override public byte[] profile(){return source.getProfile().getData();}
    @Override public GraphicsModel.Color toRgb(double c,double m,double y,double k){
        float[] rgb=source.toRGB(new float[]{(float)c,(float)m,(float)y,(float)k});
        return new GraphicsModel.Color(rgb[0],rgb[1],rgb[2]);
    }
    static CmykColorTransform configured() throws IOException {
        String path=System.getProperty("postscript.cmykProfile");
        if(path==null||path.isBlank())return null;
        try(var in=Files.newInputStream(Path.of(path))){
            byte[] data=in.readNBytes(16*1024*1024+1);
            if(data.length>16*1024*1024)throw new IllegalArgumentException("ICC profile exceeds host limit");
            return new Java2DCmykColorTransform(ICC_Profile.getInstance(data));
        }
    }
}
