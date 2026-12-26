package io.github.carstenartur.postscript;

/** Bounded vector tessellation of axial and nested radial shadings. */
final class ShadingPainter {
    private final GraphicsState graphics;
    ShadingPainter(GraphicsState graphics){this.graphics=graphics;}
    static double[] transformedBounds(double[] box,GraphicsModel.Matrix matrix){
        double[] result={Double.POSITIVE_INFINITY,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.NEGATIVE_INFINITY};
        for(double x:new double[]{box[0],box[2]})for(double y:new double[]{box[1],box[3]}){
            var p=matrix.apply(x,y);result[0]=Math.min(result[0],p.x());result[1]=Math.min(result[1],p.y());result[2]=Math.max(result[2],p.x());result[3]=Math.max(result[3],p.y());
        }
        return result;
    }
    void axialShade(double[] coords,double[] bounds,boolean[] extend,java.util.function.DoubleConsumer color){
        double dx=coords[2]-coords[0],dy=coords[3]-coords[1],length=Math.hypot(dx,dy);
        if(length<=0||!Double.isFinite(length))throw new IllegalArgumentException("rangecheck");
        double ux=dx/length,uy=dy/length;
        var basis=new GraphicsModel.Matrix(ux,uy,-uy,ux,coords[0],coords[1]);
        var inv=new GraphicsModel.Matrix(ux,-uy,uy,ux,-ux*coords[0]-uy*coords[1],uy*coords[0]-ux*coords[1]);
        var box=transformedBounds(bounds,inv);
        graphics.concat(basis);
        if(extend[0]&&box[0]<0){color.accept(0);graphics.rectPaint(new double[]{box[0],box[1],-box[0],box[3]-box[1]},GraphicsModel.Paint.FILL);}
        if(extend[1]&&box[2]>length){color.accept(1);graphics.rectPaint(new double[]{length,box[1],box[2]-length,box[3]-box[1]},GraphicsModel.Paint.FILL);}
        for(int j=0;j<256;j++){
            double a=length*j/256,b=length*(j+1)/256;
            if(b<box[0]||a>box[2])continue;
            color.accept((j+.5)/256);graphics.rectPaint(new double[]{a,box[1],length-a,box[3]-box[1]},GraphicsModel.Paint.FILL);
        }
    }
    void circle(double x,double y,double radius){if(radius>0){graphics.move(x+radius,y);graphics.arc(x,y,radius,0,360,false);graphics.close();}}
    void radialShade(double[] c,double[] box,boolean[] extend,java.util.function.DoubleConsumer color){
        if(c[2]<0||c[5]<0||c[2]==c[5]||Math.hypot(c[3]-c[0],c[4]-c[1])>Math.abs(c[5]-c[2]))throw new IllegalArgumentException("unsupported: non-nested radial shading");
        boolean ascending=c[2]<c[5];int inner=ascending?0:3,outer=ascending?3:0;
        if(extend[ascending?1:0]){
            color.accept(ascending?1:0);graphics.clear();
            var rect=graphics.rectangles(new double[]{box[0],box[1],box[2]-box[0],box[3]-box[1]});
            graphics.replacePath(rect);circle(c[outer],c[outer+1],c[outer+2]);graphics.paint(GraphicsModel.Paint.EVEN_ODD_FILL);
        }
        if(!extend[ascending?0:1]&&c[inner+2]>0){
            graphics.clear();graphics.replacePath(graphics.rectangles(new double[]{box[0],box[1],box[2]-box[0],box[3]-box[1]}));
            circle(c[inner],c[inner+1],c[inner+2]);graphics.clip(true);graphics.clear();
        }
        for(int j=255;j>=0;j--){
            double t0=ascending?j/256.0:1-j/256.0,t1=ascending?(j+1)/256.0:1-(j+1)/256.0;
            color.accept((t0+t1)/2);graphics.clear();
            circle(c[0]+t1*(c[3]-c[0]),c[1]+t1*(c[4]-c[1]),c[2]+t1*(c[5]-c[2]));
            graphics.paint(GraphicsModel.Paint.FILL);
        }
        if(extend[ascending?0:1]&&c[inner+2]>0){
            color.accept(ascending?0:1);graphics.clear();circle(c[inner],c[inner+1],c[inner+2]);graphics.paint(GraphicsModel.Paint.FILL);
        }
    }
}
