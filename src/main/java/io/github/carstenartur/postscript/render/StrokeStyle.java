package io.github.carstenartur.postscript.render;

import io.github.carstenartur.postscript.GraphicsModel.Drawing;

// PLRM §4.3 and §8.2 (setdash, setlinecap, setlinejoin, setlinewidth) define stroke state.
/** Stroke parameters in user space. Consumers compare transforms and paint separately. */
final class StrokeStyle {
    private StrokeStyle(){}
    static boolean matches(Drawing a,Drawing b){
        return Double.compare(a.lineWidth(),b.lineWidth())==0&&a.lineCap()==b.lineCap()&&a.lineJoin()==b.lineJoin()
            &&Double.compare(a.miterLimit(),b.miterLimit())==0&&Double.compare(a.dashOffset(),b.dashOffset())==0&&a.dash().equals(b.dash());
    }
}
