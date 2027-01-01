package io.github.carstenartur.postscript;

/**
 * ImageType 4 compares encoded samples before Decode and color conversion.
 *
 * PLRM §4.10.6, Table 4.25 permits one MaskColor value per component or a pair of inclusive
 * bounds for each component.
 */
final class ImageColorKey {
    private final int[] low,high;
    ImageColorKey(int components,int bits,int[] values){
        if(bits<1||bits>12||values.length!=components&&values.length!=2*components)
            throw new IllegalArgumentException("rangecheck: MaskColor");
        low=new int[components];high=new int[components];
        for(int i=0;i<components;i++){
            boolean single=values.length==components;
            low[i]=values[single?i:2*i];
            high[i]=values[single?i:2*i+1];
            if(low[i]<0||high[i]<low[i]||high[i]>=(1<<bits))
                throw new IllegalArgumentException("rangecheck: MaskColor");
        }
    }
    boolean matches(int channel,int sample){return sample>=low[channel]&&sample<=high[channel];}
}
