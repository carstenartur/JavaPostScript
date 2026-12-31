package io.github.carstenartur.postscript;

import static io.github.carstenartur.postscript.GraphicsModel.*;

/** Immutable device configuration shared by graphics checkpoints. */
record PageDevice(PageSize media, int copies, int orientation, Boolean duplex, boolean tumble, Point offset, Interpreter.Name name) {
    static final PageDevice DEFAULT=new PageDevice(null,0,0,null,false,new Point(0,0),null);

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
    boolean sameGeometry(PageDevice other){
        return java.util.Objects.equals(media,other.media)&&orientation==other.orientation&&offset.equals(other.offset);
    }
    Matrix defaultMatrix(){
        var size=pageSize();
        Matrix rotation=switch(orientation){
            case 1->new Matrix(0,1,-1,0,size.height(),0);
            case 2->new Matrix(-1,0,0,-1,size.width(),size.height());
            case 3->new Matrix(0,-1,1,0,0,size.width());
            default->Matrix.identity();
        };
        if(offset.equals(DEFAULT.offset))return rotation;
        return new Matrix(1,0,0,1,offset.x(),-offset.y()).concat(rotation);
    }
}
