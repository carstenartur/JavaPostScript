package io.github.carstenartur.postscript;

/**
 * Bounds shared by pattern and shading coordinate calculations.
 *
 * PLRM §4.9.3, Tables 4.10–4.11 distinguish the pattern matrix and shading BBox. Transform all
 * corners before forming an axis-aligned extent.
 */
final class ShadingPainter {
    private ShadingPainter(){}
    static double[] transformedBounds(double[] box,GraphicsModel.Matrix matrix){
        double[] result={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};
        for(double x:new double[]{box[0],box[2]})for(double y:new double[]{box[1],box[3]}){
            var p=matrix.apply(x,y);result[0]=Math.min(result[0],p.x());result[1]=Math.min(result[1],p.y());result[2]=Math.max(result[2],p.x());result[3]=Math.max(result[3],p.y());
        }
        return result;
    }
}
