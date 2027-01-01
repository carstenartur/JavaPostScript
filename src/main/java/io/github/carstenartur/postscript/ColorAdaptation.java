package io.github.carstenartur.postscript;

/**
 * Type 1 CRD adaptation through PQR, using column-major PostScript matrices.
 *
 * PLRM §7.1.2, Table 7.1 specifies the four reference points passed to TransformPQR and the
 * RangePQR bounds on the transformed components.
 */
final class ColorAdaptation {
    private ColorAdaptation() {}

    private static double[] point(double[] xyz,double[] matrix){
        double[] pqr=CieColor.matrix3(xyz,matrix);
        return new double[]{xyz[0],xyz[1],xyz[2],pqr[0],pqr[1],pqr[2]};
    }
    private static double[] inverse(double[] m){
        double a=m[0],b=m[3],c=m[6],d=m[1],e=m[4],f=m[7],g=m[2],h=m[5],i=m[8];
        double[] adj={e*i-f*h,f*g-d*i,d*h-e*g,c*h-b*i,a*i-c*g,b*g-a*h,b*f-c*e,c*d-a*f,a*e-b*d};
        double det=a*adj[0]+b*adj[1]+c*adj[2];
        if(!Double.isFinite(det)||det==0)throw new IllegalArgumentException("undefinedresult: MatrixPQR");
        for(int j=0;j<9;j++)adj[j]/=det;
        return adj;
    }
    @FunctionalInterface
    interface Transform {double apply(double[][] points,double value);}
    static double[] apply(double[] xyz,double[] sourceWhite,double[] sourceBlack,double[] targetWhite,
                          double[] targetBlack,double[] matrix,double[] range,Transform[] transforms){
        if(targetWhite[0]<=0||targetWhite[1]!=1||targetWhite[2]<=0)
            throw new IllegalArgumentException("rangecheck: destination white");
        double[][] points={point(sourceWhite,matrix),point(sourceBlack,matrix),
                           point(targetWhite,matrix),point(targetBlack,matrix)};
        double[] values=CieColor.matrix3(xyz,matrix);
        for(int j=0;j<3;j++){
            if(range[2*j]>range[2*j+1])throw new IllegalArgumentException("rangecheck: RangePQR");
            if(transforms!=null)values[j]=transforms[j].apply(points,values[j]);
            values[j]=Math.clamp(values[j],range[2*j],range[2*j+1]);
        }
        double[] result=CieColor.matrix3(values,inverse(matrix));
        for(double v:result)if(!Double.isFinite(v))throw new IllegalArgumentException("undefinedresult: PQR");
        return result;
    }
}
