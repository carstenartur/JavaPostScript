package io.github.carstenartur.postscript;

import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Point classification in flattened page-space paths using the selected winding rule.
 *
 * PLRM §§4.5.2–4.5.3 distinguish the signed winding count from even-odd parity for insideness
 * tests.
 */
final class PathHitTest {
    private PathHitTest(){}
    static boolean contains(List<Segment> path,Point point,boolean evenOdd,Runnable tick){
        int winding=0;Point start=null,previous=null;
        int[] work={0};
        for(var segment:PathOperations.flatten(path,.05,()->{tick.run();if(++work[0]>100000)throw new IllegalArgumentException("limitcheck: hit-test flattening");})){
            tick.run();
            switch(segment){
                case Move m->{winding+=crossing(previous,start,point);start=previous=m.point();}
                case Line l->{winding+=crossing(previous,l.point(),point);previous=l.point();}
                case Close ignored->{winding+=crossing(previous,start,point);previous=start;}
                case Curve ignored->throw new AssertionError("unflattened path");
            }
        }
        winding+=crossing(previous,start,point);
        return evenOdd?(winding&1)!=0:winding!=0;
    }
    private static int crossing(Point a,Point b,Point p){
        if(a==null||b==null)return 0;
        double side=(b.x()-a.x())*(p.y()-a.y())-(p.x()-a.x())*(b.y()-a.y());
        if(a.y()<=p.y()&&b.y()>p.y()&&side>0)return 1;
        if(a.y()>p.y()&&b.y()<=p.y()&&side<0)return -1;
        return 0;
    }
}
