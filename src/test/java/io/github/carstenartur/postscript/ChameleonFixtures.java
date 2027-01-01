package io.github.carstenartur.postscript;

import io.github.carstenartur.postscript.ChameleonFont.*;
import io.github.carstenartur.postscript.GraphicsModel.Point;
import java.util.List;
import java.util.Map;
import static io.github.carstenartur.postscript.ChameleonFont.Step.*;

/** Original MIT test design. A triangular wedge and a curved bowl share two faces. */
final class ChameleonFixtures {
    private ChameleonFixtures(){}

    private static Control fixed(double x,double y){
        return new Control(x,y,List.of());
    }

    private static Control anchor(double x,double y,double dx){
        return new Control(x,y,List.of(new Point(dx,0)));
    }

    static Master master(){return master(500);}

    static Master master(int advance){
        Control zero=fixed(0,0);
        Shape missing=new Shape(List.of(),zero,fixed(300,0),List.of());
        Shape wedge=new Shape(List.of(0),zero,anchor(advance,0,200),List.of(
                new Contour(List.of(anchor(0,0,0),anchor(400,0,200),fixed(200,700)),List.of(LINE,LINE))));
        Shape bowl=new Shape(List.of(1),zero,fixed(600,0),List.of(
                new Contour(List.of(anchor(0,0,0),anchor(0,600,0),
                        fixed(240,600),fixed(450,500),anchor(450,300,90),
                        fixed(450,100),fixed(240,0),anchor(0,0,0)),List.of(LINE,CUBIC,CUBIC))));
        Shape space=new Shape(List.of(),zero,fixed(250,0),List.of());
        return new Master("Prism",2,List.of(missing,wedge,bowl,space));
    }

    static Descriptor regular(){return regular(0);}
    static Descriptor regular(double weight){return face("Prism-Regular",weight,Map.of());}
    static Descriptor bold(){return bold(1);}
    static Descriptor bold(double weight){return face("Prism-Bold",weight,Map.of("B",650d));}

    private static Descriptor face(String name,double weight,Map<String,Double> widths){
        return new Descriptor("Prism",name,List.of(weight,weight),
                Map.of(".notdef",0,"A",1,"B",2,"space",3),Map.of(65,"A",66,"B",32,"space"),widths);
    }
}
