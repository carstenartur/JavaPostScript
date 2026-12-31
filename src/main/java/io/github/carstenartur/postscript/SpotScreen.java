package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.GraphicsModel.Threshold;
import io.github.carstenartur.postscript.GraphicsState.ColorSetup.Screen;
import io.github.carstenartur.postscript.Interpreter.State;
import java.util.ArrayList;
import java.util.HashMap;

import static io.github.carstenartur.postscript.Interpreter.error;

/** Ordinary spot screens on a square pixel lattice (PLRM §7.4). */
record SpotScreen(int dx,int dy) {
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

    static SpotScreen quantize(Screen screen,double dpi){
        double side=Math.max(1,dpi/screen.frequency());
        if(side>64)throw new CellLimit();
        double angle=Math.toRadians(screen.angle()%360);
        var cell=new SpotScreen((int)Math.round(side*Math.cos(angle)),(int)Math.round(side*Math.sin(angle)));
        if(cell.period()>MAX_PERIOD)throw new CellLimit();
        return cell;
    }
    private int area(){return dx*dx+dy*dy;}
    double frequency(double dpi){return dpi/Math.sqrt(area());}
    double angle(){return Math.toDegrees(Math.atan2(dy,dx));}

    // A horizontal or vertical period is the smallest translation that
    // projects to integer multiples of both orthogonal cell vectors.
    private int period(){
        int a=Math.abs(dx),b=Math.abs(dy);
        while(b>0){
            int next=a%b;
            a=b;
            b=next;
        }
        return area()/a;
    }

    Threshold build(State state,Screen screen){
        int n=area(),side=period(),depth=state.executionFrames.size();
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
        for(int i=0;i<n;i++)order.get(i).threshold=(char)Math.max(1,Math.round(255*(i+.5)/n));
        var values=new StringBuilder(tile.length);
        for(var sample:tile)values.append(sample.threshold);
        return new Threshold(side,side,values.toString());
    }
}
