package io.github.carstenartur.postscript;

import java.util.Map;
import java.util.List;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/**
 * Immutable device configuration shared by graphics checkpoints.
 *
 * PLRM §§6.1.1 and 6.2 describe the page device dictionary. Media, placement, delivery and
 * request policies have separate parameter groups.
 */
record PageDevice(PageSize media, int copies, int orientation, Boolean duplex, boolean tumble, Point offset, Interpreter.Name name,
                  Interpreter.Procedure install, Interpreter.Procedure beginPage, Interpreter.Procedure endPage,
                  Matrix installedMatrix, Policies policies, Point margins, ImagingBox imagingBox,List<TrapZone> defaultZones) {
    // A declaration of expected marks, independent of the actual clipping path.
    record ImagingBox(double left,double bottom,double right,double top) {
        ImagingBox {
            if(left>right||bottom>top)throw new IllegalArgumentException("rangecheck: ImagingBBox");
        }
    }
    record Policies(Map<String,Integer> codes,Interpreter.Procedure report) {
        Policies {codes=Map.copyOf(codes);}
        int action(String key){return codes.getOrDefault(key,codes.get("PolicyNotFound"));}
    }
    static final PageDevice DEFAULT=new PageDevice(null,0,0,null,false,new Point(0,0),null,null,null,null,null,
            new Policies(Map.of("PolicyNotFound",0),null),new Point(0,0),null,List.of());

    PageSize pageSize(){return media==null?new PageSize(612,792):media;}
    PageSize physicalPageSize(){
        var size=pageSize();
        return orientation%2==0?size:new PageSize(size.height(),size.width());
    }
    Sides sides(){
        if(duplex==null)return Sides.UNSPECIFIED;
        if(!duplex)return Sides.SIMPLEX;
        return tumble?Sides.SHORT_EDGE:Sides.LONG_EDGE;
    }
    PageDevice withInstallation(Matrix matrix,List<TrapZone> zones){
        return new PageDevice(media,copies,orientation,duplex,tumble,offset,name,install,beginPage,endPage,matrix,policies,margins,imagingBox,List.copyOf(zones));
    }
    Matrix defaultMatrix(double pixelsPerPoint){
        var size=pageSize();
        Matrix rotation=switch(orientation){
            case 1->new Matrix(0,1,-1,0,size.height(),0);
            case 2->new Matrix(-1,0,0,-1,size.width(),size.height());
            case 3->new Matrix(0,-1,1,0,0,size.width());
            default->Matrix.identity();
        };
        double x=offset.x()+margins.x()/pixelsPerPoint;
        double y=offset.y()+margins.y()/pixelsPerPoint;
        if(x==0&&y==0)return rotation;
        return new Matrix(1,0,0,1,x,-y).concat(rotation);
    }
}
