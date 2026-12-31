package io.github.carstenartur.postscript;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/** Collect Type 3 path paint operations in device coordinates (PLRM §8.2, charpath). */
final class GlyphPath {
    private final List<Segment> marks=new ArrayList<>();
    private final UnaryOperator<List<Segment>> stroke;
    private final Runnable tick;

    GlyphPath(boolean expandStroke,UnaryOperator<List<Segment>> stroke,Runnable tick){
        this.stroke=expandStroke?stroke:UnaryOperator.identity();
        this.tick=tick;
    }

    void capture(List<Segment> path,Paint paint){
        for(var segment:paint==Paint.STROKE?stroke.apply(path):path){
            tick.run();
            marks.add(segment);
        }
    }

    void appendTo(GraphicsState graphics,boolean restricted){
        // The builder has already applied its CTM. Do not transform the marks twice.
        var matrix=graphics.matrix();
        try{
            graphics.setMatrix(Matrix.identity());
            graphics.appendOutline(marks,Matrix.identity(),restricted);
        }finally{graphics.setMatrix(matrix);}
    }

    static int lookup(List<?> encoding,Interpreter.Name name,Runnable tick){
        int fallback=-1;
        for(int i=0;i<encoding.size();i++){
            tick.run();
            if(encoding.get(i) instanceof Interpreter.Name entry){
                if(entry.equals(name))return i;
                if(fallback<0&&entry.text().equals(".notdef"))fallback=i;
            }
        }
        if(fallback<0)throw new IllegalArgumentException("invalidfont");
        return fallback;
    }
}
