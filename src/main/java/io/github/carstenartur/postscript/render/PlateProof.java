// SPDX-License-Identifier: MIT
package io.github.carstenartur.postscript.render;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

// PLRM §4.8 identify colorant and overprint semantics for the plate preview.
/** Explicit colorants, including named inks. Never silently substitute RGB plates. */
public final class PlateProof {
    private PlateProof() {}
    @FunctionalInterface public interface Output {
        void write(String colorant,BufferedImage plate) throws IOException;
    }
    public record Summary(double peakPercent,long overLimit,Map<String,Double> coverage,
                          Map<String,Double> grams) {
        public Summary { coverage=Map.copyOf(coverage); grams=Map.copyOf(grams); }
    }

    /** Per-colorant rates are grams per square metre at solid coverage. The final image is
     * the total-ink map. Output is provisional until the method returns successfully. */
    public static Summary render(PostScriptPage page,int dpi,double limitPercent,
            Map<String,Double> rates,Output channels,java.util.function.Consumer<BufferedImage> heatmap)
            throws IOException {
        Objects.requireNonNull(channels);
        Objects.requireNonNull(heatmap);
        if (dpi<1 || dpi>1200 || !(limitPercent>=0 && limitPercent<=3200))
            throw new IllegalArgumentException("Invalid proof limits");
        for (double rate:rates.values()) if (!(rate>=0 && rate<=10000))
            throw new IllegalArgumentException("Invalid plate rate");
        var names=PostScriptAnalysis.plateNames(page);
        if (names.isEmpty()) throw new IllegalArgumentException("Native plates unavailable");
        var viewport=new Viewport(0,0,page.width(),page.height());
        double scale=dpi/72.0;
        double area=page.width()*page.height()*(.0254/72)*(.0254/72);
        if (Math.ceil(page.width()*scale)*Math.ceil(page.height()*scale)>16_000_000)
            throw new IllegalArgumentException("Proof exceeds 16 million pixels");
        var coverage=new LinkedHashMap<String,Double>();
        var grams=new LinkedHashMap<String,Double>();
        short[] totals=null;
        int width=0;
        for (String name:names) {
            var plate=new InkPlateRenderer(name,scale,16_000_000).render(page.model(),viewport);
            width=plate.getWidth();
            if (totals==null) totals=new short[Math.multiplyExact(width,plate.getHeight())];
            long sum=0;
            for (int i=0;i<totals.length;i++) {
                int value=255-(plate.getRGB(i%width,i/width)&255);
                totals[i]+= (short)value;
                sum+=value;
            }
            double fraction=sum/(255.0*totals.length);
            coverage.put(name,fraction);
            if (rates.containsKey(name)) grams.put(name,fraction*area*rates.get(name));
            channels.write(name,plate);
        }
        if (totals==null) throw new IllegalStateException("No plates");
        var map=new BufferedImage(width,totals.length/width,BufferedImage.TYPE_INT_RGB);
        int peak=0;
        long excess=0;
        for (int i=0;i<totals.length;i++) {
            peak=Math.max(peak,totals[i]);
            boolean high=100.0*totals[i]/255>limitPercent;
            if (high) excess++;
            int shade=255-Math.min(255,totals[i]/4);
            map.setRGB(i%width,i/width,high ? 0xd2004e : shade*0x010101);
        }
        heatmap.accept(map);
        return new Summary(100.0*peak/255,excess,coverage,grams);
    }
}
