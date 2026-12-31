package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsModel.Threshold;
import io.github.carstenartur.postscript.GraphicsState.ColorSetup.Screen;
import io.github.carstenartur.postscript.Interpreter.State;
import java.util.ArrayList;
import java.util.HashMap;

import static io.github.carstenartur.postscript.Interpreter.error;

/** Screen frequencies in cycles per pixel along the two device axes.
 * Both components have the same denominator (PLRM §§7.4.4 and C.3). */
record SpotScreen(int dx,int dy,int denominator,int period) {
    private static final int MAX_PERIOD=256;
    static final class CellLimit extends IllegalArgumentException {
        private static final long serialVersionUID=1L;
        CellLimit(){super("limitcheck: screen dimensions");}
    }
    private static final class Sample {
        final double spot;
        char threshold;
        Sample(double value){spot=value;}
    }

    static SpotScreen quantize(Screen screen,double dpi,boolean accurate){
        double side=Math.max(1,dpi/screen.frequency());
        if(side>64)throw new CellLimit();
        double angle=Math.toRadians(screen.angle()%360);
        double x=Math.cos(angle),y=Math.sin(angle);
        int a=(int)Math.round(side*x),b=(int)Math.round(side*y);
        int area=a*a+b*b;
        // An ordinary cell has integer sides in device space. Its least
        // horizontal repeat projects onto integer multiples of both sides.
        var ordinary=new SpotScreen(a,b,area,area/gcd(Math.abs(a),Math.abs(b)));
        if(!accurate){
            if(ordinary.period>MAX_PERIOD)throw new CellLimit();
            return ordinary;
        }
        // Fit a repeated field of cells. Minimize the displacement in
        // frequency space over feasible periods, including the ordinary
        // cell when that is already the best fit.
        double u=x/side,v=y/side;
        SpotScreen best=null;
        double error=Double.POSITIVE_INFINITY;
        for(int p=1;p<=MAX_PERIOD;p++){
            int i=(int)Math.round(p*u),j=(int)Math.round(p*v);
            if(i==0&&j==0)continue;
            double du=u-(double)i/p,dv=v-(double)j/p;
            double distance=du*du+dv*dv;
            if(distance<error){
                error=distance;
                best=new SpotScreen(i,j,p,p);
                if(error<1e-24)break;
            }
        }
        if(best==null)throw new CellLimit();
        return best;
    }
    double frequency(double dpi){return dpi*Math.hypot(dx,dy)/denominator;}
    double angle(){return Math.toDegrees(Math.atan2(dy,dx));}

    private static int gcd(int a,int b){
        while(b>0){
            int next=a%b;
            a=b;
            b=next;
        }
        return a;
    }

    Threshold build(State state,Screen screen){
        int n=denominator,side=period,depth=state.executionFrames.size();
        var phases=new HashMap<Integer,Sample>();
        var order=new ArrayList<Sample>(n);
        var tile=new Sample[side*side];
        for(int y=0;y<side;y++)for(int x=0;x<side;x++){
            state.tick();
            // Doubled pixel centres keep coincident phases identical even
            // for oblique cells. Device y increases down the raster.
            int u=Math.floorMod((2*x+1)*dx+(2*y+1)*dy,2*n);
            int v=Math.floorMod((2*y+1)*dx-(2*x+1)*dy,2*n);
            int key=u*(2*n)+v;
            Sample sample=phases.get(key);
            if(sample==null){
                int before=state.stack.size();
                state.push((double)u/n-1);
                state.push(1-(double)v/n);
                state.runProcedure(screen.spot(),depth+1);
                if(state.stack.size()!=before+1)throw error("rangecheck: spot function");
                double value=state.stack.popNumber();
                if(!(value>=-1&&value<=1))throw error("rangecheck: spot result");
                sample=new Sample(value);
                order.add(sample);
                phases.put(key,sample);
            }
            tile[y*side+x]=sample;
        }
        // A low spot value whitens first, hence needs more ink to print.
        order.sort((a,b)->Double.compare(b.spot,a.spot));
        for(int i=0;i<order.size();i++)order.get(i).threshold=(char)(256-Math.max(1,Math.round(255*(i+.5)/order.size())));
        var values=new StringBuilder(tile.length);
        for(var sample:tile)values.append(sample.threshold);
        return Threshold.gray(side,side,values.toString());
    }
}
