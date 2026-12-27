package io.github.carstenartur.postscript;
import io.github.carstenartur.document.font.Type1CharStringReader;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static io.github.carstenartur.postscript.GraphicsModel.*;

/** Basic Type 1 outline interpreter; unsupported operators fail explicitly. */
final class Type1Outline {
    record Glyph(Point advance,List<Segment> path) {Glyph {path=List.copyOf(path);}}
    private final double[] stack=new double[24];
    private int size;
    private double x,y,wx,wy,originX,originY;
    private boolean metrics,open;
    private final List<Segment> path=new ArrayList<>();
    private int remaining;
    private final double[] otherResults=new double[2];
    private int otherCount;
    private final List<Point> flexPoints=new ArrayList<>();
    private boolean flex;
    private final List<byte[]> subrs;
    private final Map<String,byte[]> components;
    private Type1Outline(List<byte[]> subrs,int limit,Map<String,byte[]> components){
        this.components=components;
        this.subrs=List.copyOf(subrs);
        remaining=limit;
    }
    static Glyph decode(byte[] bytes,int limit){return decode(bytes,List.of(),limit);}
    static Glyph decode(byte[] bytes,List<byte[]> subrs,int limit){
        return decode(bytes,subrs,limit,Map.of());
    }
    static Glyph decode(byte[] bytes,List<byte[]> subrs,int limit,Map<String,byte[]> components){
        var interpreter=new Type1Outline(subrs,limit,components);
        interpreter.run(bytes,0);
        return new Glyph(new Point(interpreter.wx,interpreter.wy),interpreter.path);
    }
    private void require(int n){if(size!=n)throw new IllegalArgumentException("charstring operands");}
    private Point point(){return new Point(x,y);}
    private void move(double dx,double dy){x+=dx;y+=dy;if(flex)return;open=true;path.add(new Move(point()));}
    private void line(double dx,double dy){if(!open)throw new IllegalArgumentException("charstring path");x+=dx;y+=dy;path.add(new Line(point()));}
    private void curve(double a,double b,double c,double d,double e,double f){
        if(!open)throw new IllegalArgumentException("charstring path");
        x+=a;y+=b;Point first=point();x+=c;y+=d;Point second=point();x+=e;y+=f;path.add(new Curve(first,second,point()));
    }
    private void component(double code,double dx,double dy){
        byte[] bytes=components.get(StandardEncoding.component(code));
        if(bytes==null)throw new IllegalArgumentException("invalidfont: missing seac component");
        // Type 1 components must be simple glyphs. Do not recurse into other seac programs.
        var part=new Type1Outline(subrs,remaining,Map.of());
        part.run(bytes,0);
        remaining=part.remaining;
        var shift=new Matrix(1,0,0,1,dx,dy);
        for(var segment:part.path)path.add(switch(segment){
            case Move m -> new Move(shift.apply(m.point().x(),m.point().y()));
            case Line l -> new Line(shift.apply(l.point().x(),l.point().y()));
            case Curve c -> new Curve(shift.apply(c.first().x(),c.first().y()),
                shift.apply(c.second().x(),c.second().y()),shift.apply(c.end().x(),c.end().y()));
            case Close c -> c;
        });
    }
    private void run(byte[] bytes,int depth){
        if(depth>=10||bytes.length>remaining)throw new IllegalArgumentException("charstring limit");
        remaining-=bytes.length;
        var reader=new Type1CharStringReader(bytes,bytes.length);
        while(reader.advance()){
            if(reader.number()){if(size==stack.length)throw new IllegalArgumentException("charstring stack");stack[size++]=reader.value();continue;}
            switch(reader.value()){
                case 13 -> {require(2);originX=x=stack[0];originY=y=0;wx=stack[1];metrics=true;}
                case 0x0c07 -> {require(4);originX=x=stack[0];originY=y=stack[1];wx=stack[2];wy=stack[3];metrics=true;}
                case 21 -> {require(2);move(stack[0],stack[1]);}
                case 22 -> {require(1);move(stack[0],0);}
                case 4 -> {require(1);move(0,stack[0]);}
                case 5 -> {require(2);line(stack[0],stack[1]);}
                case 6 -> {require(1);line(stack[0],0);}
                case 7 -> {require(1);line(0,stack[0]);}
                case 8 -> {require(6);curve(stack[0],stack[1],stack[2],stack[3],stack[4],stack[5]);}
                case 30 -> {require(4);curve(0,stack[0],stack[1],stack[2],stack[3],0);}
                case 31 -> {require(4);curve(stack[0],0,stack[1],stack[2],0,stack[3]);}
                // Type 1 closepath preserves the relative origin for the next contour.
                case 9 -> {require(0);if(open){path.add(new Close());open=false;}}
                // Type 1 hints affect grid fitting, never the unhinted outline.
                case 0x0c00 -> require(0);
                case 0x0c01,0x0c02 -> require(6);
                case 1,3 -> require(2);
                case 10 -> {
                    if(size==0)throw new IllegalArgumentException("charstring operands");
                    double index=stack[--size];
                    if(!PsNumbers.integral(index)||index<0||index>=subrs.size())throw new IllegalArgumentException("charstring subroutine index");
                    run(subrs.get((int)index),depth+1);continue;
                }
                case 11 -> {if(depth==0)throw new IllegalArgumentException("charstring return");return;}
                case 0x0c06 -> {
                    require(5);
                    if(depth!=0||!metrics||!path.isEmpty()||flex)throw new IllegalArgumentException("invalidfont: seac");
                    component(stack[3],0,0);
                    component(stack[4],originX+stack[1]-stack[0],originY+stack[2]);
                    return;
                }
                case 0x0c10 -> {
                    if(size<2)throw new IllegalArgumentException("charstring othersubr operands");
                    double sub=stack[--size],count=stack[--size];
                    if(!PsNumbers.integral(count)||count<0||count>size)throw new IllegalArgumentException("charstring othersubr operands");
                    int start=size-(int)count;
                    if(sub==3&&count==1){otherResults[0]=stack[start];otherCount=1;}
                    else if(sub==1&&count==0&&!flex){flex=true;flexPoints.clear();}
                    else if(sub==2&&count==0&&flex){if(flexPoints.size()>=7)throw new IllegalArgumentException("charstring flex");flexPoints.add(point());}
                    else if(sub==0&&count==3&&flex&&flexPoints.size()==7){
                        path.add(new Curve(flexPoints.get(1),flexPoints.get(2),flexPoints.get(3)));
                        path.add(new Curve(flexPoints.get(4),flexPoints.get(5),flexPoints.get(6)));
                        flex=false;otherResults[0]=y;otherResults[1]=x;otherCount=2;
                    } else throw new IllegalArgumentException("unsupported charstring othersubr: "+sub);
                    size=start;continue;
                }
                case 0x0c11 -> {
                    if(otherCount==0||size==stack.length)throw new IllegalArgumentException("charstring pop");
                    stack[size++]=otherResults[--otherCount];continue;
                }
                case 0x0c21 -> {require(2);x=stack[0];y=stack[1];}
                case 0x0c0c -> {
                    if(size<2||stack[size-1]==0)throw new IllegalArgumentException("charstring div");
                    stack[size-2]/=stack[size-1];size--;continue;
                }
                case 14 -> {require(0);if(depth!=0||!metrics)throw new IllegalArgumentException("charstring metrics");return;}
                default -> throw new IllegalArgumentException("unsupported charstring operator: "+reader.value());
            }
            size=0;
        }
        throw new IllegalArgumentException(depth==0?"missing charstring endchar":"missing charstring return");
    }
}
