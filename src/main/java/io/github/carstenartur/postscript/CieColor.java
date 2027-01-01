package io.github.carstenartur.postscript;

import java.util.List;
import java.util.function.Consumer;

/**
 * Column-major PostScript matrices and chromatic adaptation, without VM state.
 *
 * PLRM §4.8.3, Tables 4.5–4.8 describe the input stages and table axes. The Bradford adaptation
 * and sRGB display target are host choices.
 */
final class CieColor {
    private CieColor(){}
    static double[] matrix3(double[] a,double[] m){return new double[]{m[0]*a[0]+m[3]*a[1]+m[6]*a[2],m[1]*a[0]+m[4]*a[1]+m[7]*a[2],m[2]*a[0]+m[5]*a[1]+m[8]*a[2]};}
    static double[] toSrgb(double[] xyz,double[] white){
        // Bradford adaptation from the specified source white to sRGB D65.
        double[] bradford={.8951,-.7502,.0389,.2664,1.7135,-.0685,-.1614,.0367,1.0296};
        double[] inverse={.9869929,.4323053,-.0085287,-.1470543,.5183603,.0400428,.1599627,.0492912,.9684867};
        double[] src=matrix3(white,bradford),dst=matrix3(new double[]{.95047,1,1.08883},bradford),lms=matrix3(xyz,bradford);
        for(int j=0;j<3;j++){if(Math.abs(src[j])<1e-12)throw new IllegalArgumentException("rangecheck: CIE white point");lms[j]*=dst[j]/src[j];}
        double[] rgb=matrix3(matrix3(lms,inverse),new double[]{3.2404542,-.9692660,.0556434,-1.5371385,1.8760108,-.2040259,-.4985314,.0415560,1.0572252});
        for(int j=0;j<3;j++){double x=Math.clamp(rgb[j],0,1);rgb[j]=x<=.0031308?12.92*x:1.055*Math.pow(x,1/2.4)-.055;}return rgb;
    }

    static double[] interpolate(double[] v,int[] sizes,double[] bounds,Object data,int channels,Consumer<Object> readable,Runnable tick){
        int n=sizes.length;var low=new int[n];var frac=new double[n];
        for(int j=0;j<n;j++){
            double a=bounds==null?0:bounds[2*j],b=bounds==null?1:bounds[2*j+1];
            if(a>=b)throw new IllegalArgumentException("rangecheck: CIE axes");
            double pos=Math.clamp((v[j]-a)/(b-a),0,1)*(sizes[j]-1);
            low[j]=(int)pos;frac[j]=pos-low[j];
        }
        double[] abc=new double[channels];var indices=new int[n];
        for(int mask=0;mask<(1<<n);mask++){
            tick.run();double weight=1;
            for(int j=0;j<n;j++){
                int bit=(mask>>>j)&1;indices[j]=low[j]+bit;weight*=bit==0?1-frac[j]:frac[j];
            }
            if(weight==0)continue;
            Object row=data;
            for(int j=0;j<n-2;j++){
                if(!(row instanceof List<?> rows)||rows.size()!=sizes[j])throw new IllegalArgumentException("rangecheck: CIE table rows");
                readable.accept(rows);row=rows.get(indices[j]);
            }
            readable.accept(row);int length=row instanceof PsString str?str.length():row instanceof String str?str.length():-1;
            if(length!=(long)channels*sizes[n-2]*sizes[n-1])throw new IllegalArgumentException("rangecheck: CIE table bytes");
            int at=channels*(indices[n-2]*sizes[n-1]+indices[n-1]);
            for(int j=0;j<channels;j++)abc[j]+=weight*(row instanceof PsString str?str.get(at+j):((String)row).charAt(at+j))/255;
        }
        return abc;
    }
}
