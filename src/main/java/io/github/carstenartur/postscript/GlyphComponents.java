package io.github.carstenartur.postscript;

import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Place an already decoded component without changing the enclosing glyph's metrics.
 *
 * Adobe Type 1 Font Format v1.1 §6.4 (seac) and Adobe Technical Note 5177 Appendix C (legacy
 * endchar) define separate component placement rules. Callers resolve offsets before appending
 * the paths.
 */
final class GlyphComponents {
    private GlyphComponents(){}

    static void append(List<Segment> path,List<Segment> component,double dx,double dy){
        var shift=new Matrix(1,0,0,1,dx,dy);
        for(var segment:component)path.add(switch(segment){
            case Move m -> new Move(shift.apply(m.point().x(),m.point().y()));
            case Line l -> new Line(shift.apply(l.point().x(),l.point().y()));
            case Curve c -> new Curve(shift.apply(c.first().x(),c.first().y()),
                shift.apply(c.second().x(),c.second().y()),shift.apply(c.end().x(),c.end().y()));
            case Close c -> c;
        });
    }
}
