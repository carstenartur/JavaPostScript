import static io.github.carstenartur.postscript.GraphicsModel.*;
import static io.github.carstenartur.postscript.render.Java2DRenderer.*;
import io.github.carstenartur.postscript.render.Java2DRenderer;
import io.github.carstenartur.postscript.render.Viewport;
import java.awt.image.DataBufferInt;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Paired steady-state timing of existing display lists. Print pixels' hash outside the timer. */
public final class ScanPrimitives {
    private static Page page(int edges){
        var drawings=new ArrayList<Drawing>();
        var random=new Random(217);
        for(int i=0;i<4096;i++){
            double x=12+random.nextDouble()*488,y=12+random.nextDouble()*488;
            var path=new ArrayList<Segment>();
            double phase=random.nextDouble()*Math.PI;
            for(int j=0;j<edges;j++){
                double t=phase+j*2*Math.PI/edges;
                var point=new Point(x+10*Math.cos(t),y+9*Math.sin(t));
                path.add(j==0?new Move(point):new Line(point));
            }
            if(edges>2)path.add(new Close());
            var color=new Color(random.nextDouble(),random.nextDouble(),random.nextDouble());
            drawings.add(new Drawing(path,edges==2?Paint.STROKE:Paint.FILL,color,1,Matrix.identity()));
        }
        return new Page(drawings);
    }
    public static void main(String[] args){
        var cpu=ManagementFactory.getThreadMXBean();
        if(!cpu.isCurrentThreadCpuTimeSupported()||!cpu.isThreadCpuTimeEnabled())throw new IllegalStateException();
        var view=new Viewport(0,0,512,512);
        for(int edges:List.of(2,3,7)){
            Page page=page(edges);
            for(int dpi:List.of(72,300,600)){
                var base=new Java2DRenderer(dpi/72.0,20000000,StrokeCoverage.PREVIEW);
                var scan=new Java2DRenderer(dpi/72.0,20000000,StrokeCoverage.PREVIEW,ScanConversion.POLYGON);
                for(int i=-4;i<8;i++)for(int j=0;j<2;j++){
                    int version=(i+j)&1;
                    var renderer=version==0?base:scan;
                    long start=cpu.getCurrentThreadCpuTime();
                    var image=renderer.render(page,view);
                    long elapsed=cpu.getCurrentThreadCpuTime()-start;
                    int hash=Arrays.hashCode(((DataBufferInt)image.getRaster().getDataBuffer()).getData());
                    if(i>=0)System.out.println(edges+" "+dpi+" "+i+" "+version+" "+elapsed+" "+hash);
                }
            }
        }
    }
}
