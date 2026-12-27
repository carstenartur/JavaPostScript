package io.github.carstenartur.postscript.imageio;

import javax.imageio.ImageReadParam;

/** Source coordinates are pixels at the requested resolution. */
public final class PostScriptReadParam extends ImageReadParam {
    private int dpi = 72;

    public int getDpi() { return dpi; }

    public void setDpi(int value) {
        if (value < 1 || value > 1200) throw new IllegalArgumentException("Expected 1 to 1200 dpi");
        dpi = value;
    }
}
